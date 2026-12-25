package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.api.MultiversalTaleEvents;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.MoonPictures;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler.ScheduledTask;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Players in the main world see the true moon of the next five nights, if the admin switched our pictures on. */
@AutoService(FeatureModule.class)
public final class MoonPictureModule implements FeatureModule {

    private static final Duration SECOND = Duration.ofSeconds(1);

    /** Then one player is left alone until the next pictures. */
    private static final int TRIES = 3;

    /** Sends that failed with none working in between: then it is not one player's trouble. */
    private static final int FAILURES = 10;

    private final SkyWorlds worlds;
    private final WorldClocks clocks;
    private final MoonPictures pictures;
    private final Map<PlayerId, Map<Integer, MoonPhase>> sent = new HashMap<>();
    private final Map<PlayerId, Integer> tries = new HashMap<>();
    private int inARow;
    /** The first of the five nights the pictures are for. */
    private long from = Long.MIN_VALUE / 2;

    private PlaceSettings settings;
    private Log log;
    private ScheduledTask turning = () -> {};
    private Subscription leaving = () -> {};

    public MoonPictureModule(SkyWorlds worlds, WorldClocks clocks, MoonPictures pictures) {
        this.worlds = worlds;
        this.clocks = clocks;
        this.pictures = pictures;
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            watch(found, context.events(), context.log());
            turning = context.scheduler().schedule(SECOND, SECOND, this::turn);
        });
    }

    synchronized void watch(PlaceSettings found, MultiversalTaleEvents events, Log logs) {
        settings = found;
        log = logs;
        leaving = events.subscribe(
                PlayerLeft.class, event -> forget(event.player().id()));
    }

    @Override
    public synchronized void shutdown() {
        turning.cancel();
        leaving.close();
        restoreAllBut(List.of());
    }

    synchronized void turn() {
        try {
            Map<Integer, MoonPhase> wanted = wanted();
            Collection<PlayerId> players = wanted.isEmpty()
                    ? List.of()
                    : worlds.main().map(worlds::players).orElse(List.of());
            restoreAllBut(players);
            for (PlayerId player : players) {
                if (!wanted.equals(sent.get(player))) {
                    // Remembered first: a failure half way still has to be taken back.
                    sent.put(player, wanted);
                    show(player, wanted);
                }
            }
        } catch (RuntimeException e) {
            inARow = 0;
            tries.clear();
            settings.moonPicturesFailed();
            log.error("Our moon pictures failed and are off until the setting is switched on again", e);
            restoreAllBut(List.of());
        }
    }

    private void show(PlayerId player, Map<Integer, MoonPhase> wanted) {
        try {
            pictures.show(player, wanted);
            tries.remove(player);
            inARow = 0;
        } catch (MoonPictures.Mismatch e) {
            throw e;
        } catch (RuntimeException e) {
            if (++inARow >= FAILURES) {
                throw e;
            }
            if (tries.merge(player, 1, Integer::sum) < TRIES) {
                // Still known, so they are taken back, but not as these: tried again next second.
                sent.put(player, Map.of());
            } else {
                tries.remove(player);
                log.error("Our moon pictures could not be sent to a player, who is left alone for now", e);
            }
        }
    }

    private Map<Integer, MoonPhase> wanted() {
        return SkySettings.rules(settings)
                .filter(SkyRules::ownPictures)
                .flatMap(rules -> clocks.mainTime().map(time -> {
                    long tonight = SkyModel.nearestMidnight(SkyModel.days(time));
                    // Sent once for five nights, and anew after a change of the time.
                    if (tonight < from || tonight >= from + 5) {
                        from = tonight;
                    }
                    return new SkyModel(rules, Optional.empty()).pictures(from);
                }))
                .orElse(Map.of());
    }

    private synchronized void forget(PlayerId player) {
        sent.remove(player);
        tries.remove(player);
    }

    private void restoreAllBut(Collection<PlayerId> staying) {
        sent.keySet().removeIf(player -> {
            if (staying.contains(player)) {
                return false;
            }
            try {
                pictures.restore(player);
            } catch (RuntimeException e) {
                log.error("Hytale's moon pictures could not be given back", e);
            }
            return true;
        });
    }
}
