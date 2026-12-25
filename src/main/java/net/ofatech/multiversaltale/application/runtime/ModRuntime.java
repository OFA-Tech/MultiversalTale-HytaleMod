package net.ofatech.multiversaltale.application.runtime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.api.MultiversalTaleApiProvider;
import net.ofatech.multiversaltale.api.MultiversalTaleEvents;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.application.component.ModEventHandler;
import net.ofatech.multiversaltale.application.component.ModTask;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.component.TaskSchedule;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.ports.command.CommandRegistrar;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler.ScheduledTask;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.domain.ports.platform.CapabilityBinder;
import net.ofatech.multiversaltale.domain.ports.platform.ModPlatform;
import net.ofatech.multiversaltale.domain.ports.platform.Platform;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * Runs the mod: binds the host platform, builds and registers every discovered component, binds
 * other mods' platforms and publishes the API. Plain Java; driven by the plugin entry point.
 */
public final class ModRuntime {

    private final Platform platform;
    private final ComponentIndex index;
    private final Injector injector;
    private final CapabilityRegistry capabilities = new CapabilityRegistry();
    /** The thread that is shutting down, while it does. */
    private volatile Thread cleaner;

    private Error putOff;
    private final AtomicBoolean started = new AtomicBoolean();
    private final List<Subscription> subscriptions = new ArrayList<>();
    private final List<FeatureModule> modules = new ArrayList<>();
    private final List<ScheduledTask> scheduled = new ArrayList<>();
    private final List<ModTask> shutdownTasks = new ArrayList<>();
    private final List<Runnable> releaseActions = new ArrayList<>();

    private Log log;
    private DomainEventBus bus;
    private ModuleContext context;
    private MultiversalTaleApi api;

    public ModRuntime(Platform platform, ClassLoader classLoader) {
        this.platform = platform;
        this.index = new ComponentIndex(classLoader);
        this.injector = new Injector(index);
    }

    public void setup() {
        platform.bind(injector::bind);
        log = injector.get(Log.class);
        injector.bind(Capabilities.class, capabilities);
        bus = injector.get(DomainEventBus.class);
        injector.bind(EventPublisher.class, bus);
        injector.bind(EventAsker.class, bus);
        injector.bind(MultiversalTaleEvents.class, bus);
        context = new ModuleContext(
                capabilities, injector.get(CommandRegistrar.class), bus, injector.get(Scheduler.class), log);
        injector.bind(ModuleContext.class, context);
        bus.handOffWhen(context.scheduler()::inTurn);

        List<String> failures = new ArrayList<>();
        CommandRegistrar commands = context.commands();
        each(ModCommand.class, failures, command -> commands.register(command.spec(), command::execute));
        each(eventHandlerType(), failures, handler -> subscriptions.add(subscribe(handler)));
        each(FeatureModule.class, failures, module -> {
            if (module.isEnabled(context)) {
                module.setup(context);
                modules.add(module);
            } else {
                log.info("Module " + module.name() + " is disabled");
            }
        });
        if (!failures.isEmpty()) {
            failures.forEach(failure -> log.warn(failure));
            throw new IllegalStateException(
                    failures.size() + " component(s) could not be set up:\n- " + String.join("\n- ", failures));
        }

        platform.connect(bus);
        api = injector.get(MultiversalTaleApi.class);
        MultiversalTaleApiProvider.register(api);
        log.info("Set up on " + platform.name() + ": " + modules.size() + " module(s), " + subscriptions.size()
                + " event handler(s)");
    }

    public void start() {
        if (!started.compareAndSet(false, true)) {
            // A start that failed is not tried again either: half of it may be running.
            log.warn("Already started, so this call does nothing; a start that failed is not tried again, because"
                    + " part of it may be running");
            return;
        }
        ModLookup mods = injector.get(ModLookup.class);
        for (Class<? extends ModPlatform> type : index.providers(ModPlatform.class)) {
            guarded("bind " + type.getSimpleName(), () -> bindModPlatform(type, mods));
        }
        for (FeatureModule module : modules) {
            guarded("start " + label(module), () -> module.start(context));
        }
        Scheduler scheduler = context.scheduler();
        for (Class<? extends ModTask> type : index.providers(ModTask.class)) {
            guarded("schedule task " + type.getSimpleName(), () -> schedule(injector.get(type), scheduler));
        }
    }

    public void shutdown() {
        cleaner = Thread.currentThread();
        try {
            cleanUp();
        } finally {
            cleaner = null;
        }
        Error serious = putOff;
        putOff = null;
        if (serious != null) {
            throw serious;
        }
    }

    /** Every item by itself: one that throws never skips the rest. */
    private void cleanUp() {
        if (api != null) {
            MultiversalTaleApi registered = api;
            api = null;
            guarded("withdraw the API", () -> MultiversalTaleApiProvider.unregister(registered));
        }
        scheduled.forEach(task -> guarded("cancel a task", task::cancel));
        scheduled.clear();
        shutdownTasks.forEach(task -> guarded("run task " + task.getClass().getSimpleName(), task::run));
        shutdownTasks.clear();
        reversed(modules).forEach(module -> guarded("shut down " + label(module), module::shutdown));
        modules.clear();
        reversed(releaseActions).forEach(action -> guarded("release a mod platform", action));
        releaseActions.clear();
        guarded("forget the capabilities", capabilities::clear);
        subscriptions.forEach(subscription -> guarded("close a subscription", subscription::close));
        subscriptions.clear();
        if (bus != null) {
            guarded("clear the listeners", bus::clear);
        }
    }

    private <T> void each(Class<T> type, List<String> failures, Consumer<T> action) {
        for (Class<? extends T> implementation : index.providers(type)) {
            try {
                action.accept(injector.get(implementation));
            } catch (RuntimeException e) {
                failures.add(implementation.getName() + ": " + e.getMessage());
                log.error("Could not set up " + implementation.getName(), e);
            }
        }
    }

    private Subscription subscribe(ModEventHandler<?> handler) {
        return subscribeTyped(handler);
    }

    private <E extends DomainEvent> Subscription subscribeTyped(ModEventHandler<E> handler) {
        return bus.subscribe(handler.eventType(), handler::handle);
    }

    private void bindModPlatform(Class<? extends ModPlatform> type, ModLookup mods) {
        ModPlatform descriptor;
        try {
            descriptor = injector.get(type);
        } catch (RuntimeException e) {
            log.error("Could not create mod platform " + type.getName(), e);
            return;
        }
        if (!mods.isLoaded(descriptor.modId())) {
            log.debug(descriptor.modId() + " is not installed; " + type.getSimpleName() + " stays inactive");
            return;
        }
        StagedBinding binding = new StagedBinding();
        try {
            descriptor.bind(binding);
            binding.commit();
            log.info("Integrated with " + descriptor.modId());
        } catch (OutOfMemoryError | InternalError e) {
            binding.rollback();
            throw e;
        } catch (RuntimeException | Error e) {
            binding.rollback();
            log.error("Integration with " + descriptor.modId() + " failed; it stays inactive", e);
        }
    }

    private void schedule(ModTask task, Scheduler scheduler) {
        Runnable work = () -> guarded("run task " + task.getClass().getSimpleName(), task::run);
        TaskSchedule plan = task.schedule();
        scheduled.add(plan.period()
                .map(period -> scheduler.schedule(plan.initialDelay(), period, work))
                .orElseGet(() -> scheduler.runLater(plan.initialDelay(), work)));
        if (task.runOnShutdown()) {
            shutdownTasks.add(task);
        }
    }

    private void guarded(String action, Runnable work) {
        try {
            work.run();
        } catch (OutOfMemoryError | InternalError e) {
            if (Thread.currentThread() != cleaner) {
                throw e;
            }
            log.error("Failed to " + action, e);
            // The first one is what went wrong; a later one goes with it.
            if (putOff == null) {
                putOff = e;
            } else if (putOff != e) {
                putOff.addSuppressed(e);
            }
        } catch (RuntimeException | Error e) {
            // Also what another mod's code throws, so that the other modules still get their turn.
            log.error("Failed to " + action, e);
        }
    }

    /** Without asking the module: what it answers is its code, and runs inside the guard or not at all. */
    private static String label(FeatureModule module) {
        return "module " + module.getClass().getSimpleName();
    }

    @SuppressWarnings("unchecked")
    private static Class<ModEventHandler<?>> eventHandlerType() {
        return (Class<ModEventHandler<?>>) (Class<?>) ModEventHandler.class;
    }

    private static <T> List<T> reversed(List<T> items) {
        List<T> copy = new ArrayList<>(items);
        Collections.reverse(copy);
        return copy;
    }

    private final class StagedBinding implements CapabilityBinder {

        private final Map<Class<?>, Object> provided = new LinkedHashMap<>();
        private final List<Runnable> releases = new ArrayList<>();

        @Override
        public <T> void provide(Class<T> capability, Supplier<? extends T> factory) {
            provided.put(capability, capability.cast(factory.get()));
        }

        @Override
        public <T> T service(Class<T> type) {
            return injector.get(type);
        }

        @Override
        public void onRelease(Runnable action) {
            releases.add(action);
        }

        void commit() {
            provided.forEach((capability, implementation) -> {
                if (!capabilities.offer(capability, implementation)) {
                    log.warn(capability.getSimpleName() + " is already provided by another mod; keeping the first");
                }
            });
            releaseActions.addAll(releases);
        }

        void rollback() {
            reversed(releases).forEach(action -> guarded("roll back a mod platform", action));
        }
    }
}
