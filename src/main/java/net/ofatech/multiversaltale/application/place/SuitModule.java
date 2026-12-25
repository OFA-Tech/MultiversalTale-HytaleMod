package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.danger.SuitKinds;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Drift;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus.Note;
import net.ofatech.multiversaltale.domain.model.space.WayBack;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.SuitDisplay;
import net.ofatech.multiversaltale.domain.ports.game.SuitDisplay.Refusal;
import net.ofatech.multiversaltale.domain.ports.game.Thrusters;
import net.ofatech.multiversaltale.domain.ports.place.SuitTables;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

/** What a worn suit does: gives air and pressure, takes in new gas, pushes, and shows how much is left. */
@AutoService(FeatureModule.class)
public final class SuitModule implements FeatureModule {

    /** How long a second press counts as the answer to "only enough to get back". */
    private static final Duration ANSWER_TIME = Duration.ofSeconds(5);

    /** Without a press for this long, the next one is a new press and not a held button. */
    private static final Duration LET_GO = Duration.ofSeconds(1);

    private static final double SAME_SPEED = 1e-6;

    private final PlaceExposure exposure;
    private final PlaceAir air;
    private final Bodies bodies;
    private final Thrusters thrusters;
    private final DriftModule drifting;
    private final DangerModule dangers;
    private final Clock clock;

    private final Map<PlayerId, SuitStatus> shown = new ConcurrentHashMap<>();
    private final Map<PlayerId, Boolean> hadGas = new ConcurrentHashMap<>();
    /** The last press of players who were asked whether to push anyway. */
    private final Map<PlayerId, Instant> asked = new ConcurrentHashMap<>();

    private volatile Optional<SuitDisplay> display = Optional.empty();
    private volatile PlaceSettings settings;
    private Subscription leaving = () -> {};
    private final SuitKinds kinds;

    public SuitModule(
            PlaceExposure exposure,
            PlaceAir air,
            Bodies bodies,
            Thrusters thrusters,
            DriftModule drifting,
            DangerModule dangers,
            Clock clock,
            SuitKinds kinds) {
        this.kinds = kinds;
        this.exposure = exposure;
        this.air = air;
        this.bodies = bodies;
        this.thrusters = thrusters;
        this.drifting = drifting;
        this.dangers = dangers;
        this.clock = clock;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
        thrusters.onPress(this::press);
        leaving = context.events().subscribe(PlayerLeft.class, event -> {
            PlayerId player = event.player().id();
            shown.remove(player);
            hadGas.remove(player);
            asked.remove(player);
        });
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(SuitTables.class).ifPresent(tables -> kinds.start(tables.suits()));
        display = context.capabilities().find(SuitDisplay.class);
        settings = context.capabilities().find(PlaceSettings.class).orElse(null);
    }

    @Override
    public void shutdown() {
        leaving.close();
        settings = null;
        kinds.stop();
    }

    private void turn(LivingBody body) {
        PlayerId player = body.player();
        PlaceSettings now = settings;
        boolean used = now != null && !body.dead() && body.canBeHurt() && exposure.needsGas(player, body.head(), now);
        Optional<Suit> suit = body.suit().map(worn -> {
            Suit next = worn;
            if (used) {
                next = worn.afterBreathing(1);
            } else if (body.headInAir() && air.fillsSuits(player, body.head())) {
                next = worn.refilled(1);
            }
            if (next.gas() != worn.gas()) {
                body.keepGas(next.gas());
            }
            return next;
        });

        boolean hasGas = suit.filter(worn -> worn.cover(Danger.AIR) > 0).isPresent();
        Boolean before = hadGas.put(player, hasGas);
        if (before == null || before != hasGas) {
            body.askBreathAgain();
        }

        if (suit.isPresent() && (used || drifting.drift(player).isPresent())) {
            show(player, suit.get());
        } else if (shown.remove(player) != null) {
            display.ifPresent(found -> found.hide(player));
        }
    }

    private void press(Thrusters.Press press) {
        PlayerId player = press.player();
        // Hytale only stops the hands of a passed out player on their own computer.
        if (dangers.passedOut(player)) {
            return;
        }
        Optional<Suit> worn = press.suit();
        Optional<Drift> drift = drifting.drift(player);
        if (worn.isEmpty()) {
            refuse(player, Refusal.NO_SUIT);
        } else if (drift.isEmpty()) {
            refuse(player, Refusal.NOT_FLOATING);
        } else if (!worn.get().thrusters()) {
            refuse(player, Refusal.NO_THRUSTERS);
        } else if (!worn.get().canPush()) {
            refuse(player, Refusal.NO_GAS);
        } else {
            push(press, worn.get(), drift.get());
        }
    }

    private void push(Thrusters.Press press, Suit suit, Drift drift) {
        PlayerId player = press.player();
        boolean answers = waitsForAnswer(player);
        if (answers && asked.get(player).plus(LET_GO).isAfter(clock.now())) {
            asked.put(player, clock.now());
            return;
        }
        Drift next = press.brake() ? drift.braked() : drift.pushed(press.look());
        if (next.speed().minus(drift.speed()).length() < SAME_SPEED) {
            return;
        }
        if (!answers && WayBack.asksFirst(drift, next, drifting.home(player), drifting.pulls(player), suit.gas())) {
            asked.put(player, clock.now());
            show(player, suit);
            return;
        }
        asked.remove(player);
        drifting.steer(player, next.speed());
        Suit after = suit.afterPush();
        press.keepGas(after.gas());
        show(player, after);
    }

    private boolean waitsForAnswer(PlayerId player) {
        Instant since = asked.get(player);
        return since != null && since.plus(ANSWER_TIME).isAfter(clock.now());
    }

    private void refuse(PlayerId player, Refusal why) {
        display.ifPresent(found -> found.refuse(player, why));
    }

    private void show(PlayerId player, Suit suit) {
        SuitStatus status = status(player, suit);
        if (!status.equals(shown.put(player, status))) {
            display.ifPresent(found -> found.show(player, status));
        }
    }

    private SuitStatus status(PlayerId player, Suit suit) {
        Optional<Drift> drift = drifting.drift(player);
        Optional<Vec> home = drifting.home(player);
        int percent = suit.percent();
        OptionalDouble speed = drift.isEmpty()
                ? OptionalDouble.empty()
                : OptionalDouble.of(Math.round(drift.get().speed().length() * 10) / 10.0);
        OptionalInt distance = drift.isEmpty() || home.isEmpty()
                ? OptionalInt.empty()
                : OptionalInt.of((int)
                        Math.round(home.get().minus(drift.get().position()).length()));
        Note note = note(player, suit, percent, drift, home);
        Optional<String> inTheWay = note == Note.IN_THE_WAY ? drifting.inTheWay(player) : Optional.empty();
        return new SuitStatus(note, percent, speed, distance, inTheWay);
    }

    private Note note(PlayerId player, Suit suit, int percent, Optional<Drift> drift, Optional<Vec> home) {
        if (waitsForAnswer(player)) {
            return Note.ASKS_AGAIN;
        }
        if (drifting.inTheWay(player).isPresent()) {
            return Note.IN_THE_WAY;
        }
        boolean cannotReturn = drift.filter(
                        now -> WayBack.of(now, home, drifting.pulls(player), suit.thrusters() ? suit.gas() : 0)
                                        .answer()
                                == WayBack.Answer.NOT_ENOUGH)
                .isPresent();
        if (cannotReturn) {
            return Note.CANNOT_RETURN;
        }
        if (percent <= 10) {
            return Note.VERY_LOW;
        }
        return percent <= 25 ? Note.LOW : Note.NONE;
    }
}
