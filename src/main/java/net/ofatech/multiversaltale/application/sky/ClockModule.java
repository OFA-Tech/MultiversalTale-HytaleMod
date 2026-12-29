package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.place.PlaceWorlds;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.FixedSky;
import net.ofatech.multiversaltale.domain.model.place.PlaceRules;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.PlayerMovement;
import net.ofatech.multiversaltale.domain.ports.game.PlayerTime;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler.ScheduledTask;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.TimeKeeper;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.place.WorldJumps;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.sciencecore.domain.science.Unit;

/** Gives every place its jump and the length of its day, and keeps the Moon's clock in step with the moon in the sky. */
@AutoService(FeatureModule.class)
public final class ClockModule implements FeatureModule {

    /** Real seconds a clock may be wrong. */
    private static final double TOLERANCE = 5;

    private static final double SECONDS_PER_DAY = Unit.DAY.toSi(1);

    /** Noon as a share of one day; Hytale's {@code dayProgressToInstant(0.5)}. */
    private static final double NOON_DAY_PROGRESS = 0.5;

    private final Places places;
    private final OwnWorlds ownWorlds;
    private final WorldClocks clocks;

    /** Worlds whose clock was right once, so a wrong one means that somebody or something moved the time. */
    private final Set<String> inStep = new HashSet<>();

    /** Floating worlds whose paused clock we restarted once at noon; never restarted again. */
    // shortcut: a pause at exactly noon is undone once after a server restart; save a mark if a
    // released version ever had the stopped clock.
    private final Set<String> restarted = new HashSet<>();

    private final Failures failures = new Failures();
    private final Set<String> logged = new HashSet<>();

    private record FixedSkyShown(String world, double progress) {}

    /** Players whose sky we are holding to a fixed instant right now, and the world they are in. */
    private final Map<PlayerId, FixedSkyShown> overridden = new ConcurrentHashMap<>();

    private final Set<String> stopped = new HashSet<>();
    /** The worlds whose time is ours, as told to other mods. */
    private final Map<String, Subscription> kept = new HashMap<>();

    private final PlayerTime playerTime;
    private TimeKeeper keeper = world -> () -> {};
    private Subscription changes = () -> {};
    private Subscription leaving = () -> {};
    private ScheduledTask turning = () -> {};

    private final WorldJumps jumps;

    private final PlaceWorlds worlds;

    private final Bodies bodies;

    public ClockModule(
            Places places,
            OwnWorlds ownWorlds,
            WorldClocks clocks,
            WorldJumps jumps,
            Bodies bodies,
            PlaceWorlds worlds,
            PlayerTime playerTime) {
        this.bodies = bodies;
        this.jumps = jumps;
        this.worlds = worlds;
        this.places = places;
        this.ownWorlds = ownWorlds;
        this.clocks = clocks;
        this.playerTime = playerTime;
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(TimeKeeper.class).ifPresent(found -> keeper = found);
        context.capabilities()
                .find(PlayerMovement.class)
                .ifPresent(movement -> bodies.everySecond(body ->
                        movement.jump(body.player(), jumps.scale(body.head().world()))));
        // Hold each player in open space to a fixed noon sky; the clock itself keeps running.
        bodies.everySecond(this::trackSky);
        leaving = context.events()
                .subscribe(PlayerLeft.class, event -> clearPlayer(event.player().id()));
        context.capabilities().find(PlaceSettings.class).ifPresent(settings -> {
            Runnable turn = () -> turn(settings, context.log());
            turning = context.scheduler().schedule(Duration.ofSeconds(1), Duration.ofMinutes(1), turn);
            changes = settings.onRealismChange(turn);
            // The next turn may be a minute away, and whoever opened the world is about to arrive.
            worlds.whenOpened(place -> {
                if (ownWorlds.made(place.worldName())) {
                    jump(place, settings.realism(), settings.jumpCap());
                    opened(place, settings, context.log());
                }
            });
        });
    }

    @Override
    public void shutdown() {
        turning.cancel();
        changes.close();
        leaving.close();
        worlds.whenOpened(place -> {});
        jumps.release();
        kept.values().forEach(Subscription::close);
        kept.clear();
        // Take the fixed sky back from everyone who still has it.
        overridden.forEach((player, shown) -> playerTime.clear(player));
        overridden.clear();
    }

    private synchronized void opened(PlaceSheet place, PlaceSettings settings, Log log) {
        turn(place, settings.realism(), settings.jumpCap(), SkySettings.rules(settings), log);
    }

    private synchronized void turn(PlaceSettings settings, Log log) {
        Realism realism = settings.realism();
        int jumpCap = settings.jumpCap();
        Optional<SkyRules> sky = SkySettings.rules(settings);
        for (PlaceSheet place : places.all()) {
            try {
                turn(place, realism, jumpCap, sky, log);
                failures.worked(place.worldName());
            } catch (Throwable e) {
                failures.report(log, place.worldName(), "The clock of " + place.worldName() + " could not be set", e);
            }
        }
    }

    private void turn(PlaceSheet place, Realism realism, int jumpCap, Optional<SkyRules> sky, Log log) {
        String world = place.worldName();
        Optional<LocalDateTime> now = clocks.time(world);
        if (now.isEmpty() || !ownWorlds.made(world)) {
            return;
        }
        // Before the sky: the jump does not depend on it.
        jump(place, realism, jumpCap);
        // A fixed sky is lit by its star, so it has no day or night, whatever the settings say.
        if (place.sky().isPresent()) {
            if (!place.floating()) {
                // A ground place that followed the month and whose clock we stopped runs again;
                // an admin's pause is not ours to undo.
                letGo(world);
            }
            openSpaceClock(world, now.get(), place);
            return;
        }
        if (sky.isEmpty() || !(place.dayLength() instanceof Fact.Known<Double>)) {
            clocks.setDay(world, OptionalDouble.empty());
            letGo(world);
            release(world);
            return;
        }
        boolean followsMonth = followsMonth(places, place);
        double days = mainDays(places, place, realism, sky.get());
        // The main world's day and night can run at different speeds, and the Moon has to keep up with both.
        double speed = followsMonth ? clocks.mainSpeed() : 0;
        double daySeconds = days * (speed > 0 ? SECONDS_PER_DAY / speed : clocks.mainDaySeconds());
        clocks.setDay(world, OptionalDouble.of(daySeconds));
        if (followsMonth) {
            SkyModel model = new SkyModel(sky.get(), Optional.empty());
            clocks.mainTime()
                    .map(time -> model.moonClock(SkyModel.days(time)))
                    .ifPresent(right -> follow(world, now.get(), right, daySeconds, log));
            if (speed > 0) {
                stopped.remove(world);
            } else {
                stopped.add(world);
            }
            clocks.setStopped(world, speed <= 0);
            keep(world);
        } else {
            letGo(world);
            release(world);
        }
    }

    private synchronized void openSpaceClock(String world, LocalDateTime now, PlaceSheet place) {
        clocks.setDay(world, OptionalDouble.empty());
        release(world);
        // An older version stopped this clock at exactly noon. Any other stopped time is an admin's,
        // and only old open-space saves count: ground places never get this restart.
        if (place.floating() && now.toLocalTime().equals(LocalTime.NOON) && restarted.add(world)) {
            stopped.remove(world);
            clocks.setStopped(world, false);
        }
    }

    private void keep(String world) {
        kept.computeIfAbsent(world, keeper::keep);
    }

    private void release(String world) {
        Subscription held = kept.remove(world);
        if (held != null) {
            held.close();
        }
    }

    /** Once a second, on the player's world thread: hold a player to the fixed sky of their place,
     *  and let it go when they leave. Sends only when the player's world changes or the fixed value changes
     *  (a reload that swaps day for night re-sends within a second). */
    private void trackSky(LivingBody body) {
        PlayerId player = body.player();
        String world = body.head().world();
        Optional<FixedSky> sky = ownWorlds.made(world)
                ? places.in(world).map(PlaceSheet::sky).flatMap(Function.identity())
                : Optional.empty();
        FixedSkyShown before = overridden.get(player);
        if (sky.isPresent()) {
            // Open space is looked at by night, or no stars are drawn; what the sun gives there stays with the sheet.
            boolean floating = places.in(world).map(PlaceSheet::floating).orElse(false);
            double progress = floating ? FixedSky.NIGHT.progress() : sky.get().progress();
            if (before == null || !world.equals(before.world()) || progress != before.progress()) {
                playerTime.show(player, progress);
                overridden.put(player, new FixedSkyShown(world, progress));
            }
        } else if (before != null) {
            playerTime.clear(player);
            overridden.remove(player);
        }
    }

    private void clearPlayer(PlayerId player) {
        FixedSkyShown before = overridden.remove(player);
        if (before != null) {
            playerTime.clear(player);
        }
    }

    /** How many of the main world's days one day in this place lasts. */
    public static double mainDays(Places places, PlaceSheet place, Realism realism, SkyRules sky) {
        return followsMonth(places, place)
                ? sky.month().days()
                : PlaceRules.of(place.gravity(), place.dayLength(), realism).dayScale();
    }

    private static boolean followsMonth(Places places, PlaceSheet place) {
        return places.body(place.id())
                .flatMap(SkyBody::orbit)
                .filter(orbit -> orbit.facesParent() && orbit.around().equals(SkyEvent.MAIN_WORLD))
                .isPresent();
    }

    private void jump(PlaceSheet place, Realism realism, int jumpCap) {
        jumps.set(
                place.worldName(),
                PlaceRules.of(place.gravity(), place.dayLength(), realism, jumpCap)
                        .speedScale());
    }

    /** Lets the time go on in a world that no longer follows the main one, if it was us who stopped it. */
    private void letGo(String world) {
        if (stopped.remove(world)) {
            clocks.setStopped(world, false);
        }
    }

    private void follow(String world, LocalDateTime now, LocalDateTime right, double daySeconds, Log log) {
        double wrong = Duration.between(now, right).abs().toSeconds() * daySeconds / SECONDS_PER_DAY;
        if (wrong > TOLERANCE) {
            clocks.setTime(world, right);
            if (inStep.contains(world) && logged.add(world)) {
                log.info("Set the clock of " + world
                        + " again. It follows the main world, so change the time there. This is logged only once.");
            }
        }
        inStep.add(world);
    }
}
