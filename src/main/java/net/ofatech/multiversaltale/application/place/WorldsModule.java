package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.DayStarted;
import net.ofatech.multiversaltale.domain.event.NightStarted;
import net.ofatech.multiversaltale.domain.event.PlaceChanged;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Sun;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Tells other mods when a day or a night starts and when a place changes. */
@AutoService(FeatureModule.class)
public final class WorldsModule implements FeatureModule {

    private static final Duration SECOND = Duration.ofSeconds(1);

    private final Places places;
    private final OwnWorlds ownWorlds;
    private final WorldClocks clocks;
    private final SkyWorlds worlds;
    private final EventPublisher events;
    private final Map<String, Boolean> days = new HashMap<>();
    private final Map<String, PlaceSheet> sheets = new HashMap<>();
    private final Failures failures = new Failures();
    private Subscription booting = () -> {};
    private Scheduler.ScheduledTask task = () -> {};
    private Log log;
    private boolean looked;

    public WorldsModule(
            Places places, OwnWorlds ownWorlds, WorldClocks clocks, SkyWorlds worlds, EventPublisher events) {
        this.places = places;
        this.ownWorlds = ownWorlds;
        this.clocks = clocks;
        this.worlds = worlds;
        this.events = events;
    }

    @Override
    public void start(ModuleContext context) {
        log = context.log();
        booting = context.events().subscribe(ServerStarted.class, event -> firstLook());
        task = context.scheduler().schedule(SECOND, SECOND, this::turn);
    }

    @Override
    public void shutdown() {
        task.cancel();
        booting.close();
    }

    /** What is there when all mods have started is not news: other mods add their places while they start. */
    private synchronized void firstLook() {
        changes();
        looked = true;
    }

    private void turn() {
        // Published outside our lock: listeners are other mods' code.
        changes().forEach(events::publish);
        List<String> names = new ArrayList<>();
        worlds.main().ifPresent(names::add);
        places.all().forEach(place -> names.add(place.worldName()));
        days.keySet().retainAll(names);
        boolean main = worlds.main().isPresent();
        for (int i = 0; i < names.size(); i++) {
            String world = names.get(i);
            try {
                Optional<Vec> sun = main && i == 0 || ownWorlds.made(world)
                        ? clocks.time(world).map(Sun::at)
                        : Optional.empty();
                failures.worked(world);
                if (sun.isEmpty()) {
                    days.remove(world);
                    continue;
                }
                boolean day = sun.get().y() > 0;
                Boolean before = days.put(world, day);
                if (before != null && before != day) {
                    events.publish(day ? new DayStarted(world) : new NightStarted(world));
                }
            } catch (Throwable e) {
                if (failures.news(world, e)) {
                    log.error("The sun of " + world + " could not be read", e);
                }
            }
        }
    }

    private synchronized List<PlaceChanged> changes() {
        List<PlaceChanged> changed = new ArrayList<>();
        Set<String> present = new HashSet<>();
        List<PlaceSheet> told = new ArrayList<>(places.all());
        places.main().ifPresent(told::add);
        for (PlaceSheet place : told) {
            present.add(place.id());
            if (!place.equals(sheets.put(place.id(), place)) && looked) {
                changed.add(new PlaceChanged(place.id()));
            }
        }
        sheets.keySet().removeIf(id -> {
            boolean removed = !present.contains(id);
            if (removed && looked) {
                changed.add(new PlaceChanged(id));
            }
            return removed;
        });
        return changed;
    }
}
