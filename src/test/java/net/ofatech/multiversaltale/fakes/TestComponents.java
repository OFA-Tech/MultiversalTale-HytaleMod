package net.ofatech.multiversaltale.fakes;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.application.component.ModEventHandler;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.ports.command.ArgType;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.command.Reply;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

/** Components that exist only in tests, discovered through the test component index. */
public final class TestComponents {

    private TestComponents() {}

    /** Offered by {@link TestModPlatforms.Working}. */
    public interface Motto {
        String text();
    }

    @AutoService(ModCommand.class)
    public static final class WaveCommand implements ModCommand {

        public WaveCommand() {}

        @Override
        public CommandSpec spec() {
            return CommandSpec.named("test-wave")
                    .arg("player", ArgType.STRING, "Who to wave at")
                    .permission("wave");
        }

        @Override
        public Result<Reply> execute(CommandContext context) {
            String name = context.string("player");
            return name.isBlank()
                    ? Result.failure(Error.validation("Wave.EmptyTarget", "Tell me who to wave at."))
                    : Result.success(Reply.of("You waved at " + name + "."));
        }
    }

    public static java.util.List<String> order;

    /** Tells when it starts and stops. Off unless a test turns the two on. */
    @AutoService(FeatureModule.class)
    public static final class FirstModule implements FeatureModule {

        public FirstModule() {}

        @Override
        public String name() {
            return "First";
        }

        @Override
        public boolean isEnabled(ModuleContext context) {
            return order != null;
        }

        @Override
        public void setup(ModuleContext context) {}

        @Override
        public void start(ModuleContext context) {
            order.add("start " + name());
        }

        @Override
        public void shutdown() {
            order.add("stop " + name());
        }
    }

    /** Tells when it starts and stops. Off unless a test turns the two on. */
    @AutoService(FeatureModule.class)
    public static final class SecondModule implements FeatureModule {

        public SecondModule() {}

        @Override
        public String name() {
            return "Second";
        }

        @Override
        public boolean isEnabled(ModuleContext context) {
            return order != null;
        }

        @Override
        public void setup(ModuleContext context) {}

        @Override
        public void start(ModuleContext context) {
            order.add("start " + name());
        }

        @Override
        public void shutdown() {
            order.add("stop " + name());
        }
    }

    /** A module of another kind of mistake: its name can throw. Off unless a test turns it on. */
    @AutoService(FeatureModule.class)
    public static final class OddModule implements FeatureModule {

        public static boolean enabled;
        public static java.lang.Error nameThrows;
        public static boolean started;
        public static Runnable starting = () -> {};

        public OddModule() {}

        @Override
        public String name() {
            if (nameThrows != null) {
                throw nameThrows;
            }
            return "odd";
        }

        @Override
        public boolean isEnabled(ModuleContext context) {
            return enabled;
        }

        @Override
        public void setup(ModuleContext context) {}

        @Override
        public void start(ModuleContext context) {
            starting.run();
            started = true;
        }

        @Override
        public void shutdown() {
            started = false;
        }
    }

    @SuppressWarnings("rawtypes")
    @AutoService(ModEventHandler.class)
    public static final class MottoOnJoin implements ModEventHandler<PlayerJoined> {

        private final Messenger messenger;
        private final Capabilities capabilities;

        public MottoOnJoin(Messenger messenger, Capabilities capabilities) {
            this.messenger = messenger;
            this.capabilities = capabilities;
        }

        @Override
        public Class<PlayerJoined> eventType() {
            return PlayerJoined.class;
        }

        @Override
        public void handle(PlayerJoined event) {
            String motto = capabilities.find(Motto.class).map(Motto::text).orElse("No motto");
            messenger.send(event.player().id(), motto);
        }
    }
}
