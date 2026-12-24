package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Meters;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.model.danger.Stage;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;

/** Moves every player's danger meters once a second, and does what full meters do. */
@AutoService(FeatureModule.class)
public final class DangerModule implements FeatureModule {

    /** Share of the breath bar that Hytale takes each second from a player who cannot breathe. */
    private static final double HYTALE_BREATH = 0.06;

    private final List<Danger> dangers = Danger.OURS;
    private final PlaceExposure exposure;
    private final Bodies bodies;

    /**
     * Kept while a player is offline, so logging out neither heals nor harms.
     * shortcut: a restart empties them, save them once ControlCore 0.23 is required.
     */
    private final Map<PlayerId, Meters> meters = new ConcurrentHashMap<>();

    private final Map<PlayerId, Map<Danger, Stage>> shown = new ConcurrentHashMap<>();
    private volatile PlaceSettings settings;
    private volatile DangerWarnings warnings = (player, danger, stage) -> {};
    private Subscription leaving = () -> {};

    public DangerModule(PlaceExposure exposure, Bodies bodies) {
        this.exposure = exposure;
        this.bodies = bodies;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
        leaving = context.events()
                .subscribe(
                        PlayerLeft.class, event -> shown.remove(event.player().id()));
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(DangerWarnings.class).ifPresent(found -> warnings = found);
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> settings = found);
    }

    @Override
    public void shutdown() {
        leaving.close();
        settings = null;
    }

    boolean passedOut(PlayerId player) {
        return meters.getOrDefault(player, Meters.EMPTY).passedOut();
    }

    private void turn(LivingBody body) {
        PlaceSettings now = settings;
        if (now == null) {
            return;
        }
        if (body.dead()) {
            update(body, Meters.EMPTY, false);
            return;
        }
        Map<Danger, Double> factors = factors(body, now);
        Meters.Step step = meters.getOrDefault(body.player(), Meters.EMPTY).after(dangers, factors, 1);
        double air = factors.getOrDefault(Danger.AIR, 0.0);
        update(body, step.meters(), air > 0);
        if (air > 0 && air != 1) {
            body.addBreath(HYTALE_BREATH * (1 - air));
        }
        step.harm().forEach(body::hurt);
    }

    private Map<Danger, Double> factors(LivingBody body, PlaceSettings now) {
        boolean allOff = dangers.stream().allMatch(danger -> now.speed(danger) == 0);
        if (allOff || !body.canBeHurt()) {
            return Map.of();
        }
        return exposure.of(body).factors(danger -> Rating.NORMAL, body.suit().orElse(Suit.NONE), now::speed);
    }

    private void update(LivingBody body, Meters next, boolean noAir) {
        PlayerId player = body.player();
        if (next.equals(Meters.EMPTY)) {
            meters.remove(player);
        } else {
            meters.put(player, next);
        }
        body.suffer(afflictions(next));

        Map<Danger, Stage> stages = new HashMap<>();
        for (Danger danger : dangers) {
            stages.put(danger, next.stage(danger));
        }
        // Hytale's own breath bar and drowning show the rest.
        stages.put(Danger.AIR, noAir ? Stage.FIRST_SIGN : Stage.NONE);
        Map<Danger, Stage> before = shown.put(player, stages);
        stages.forEach((danger, stage) -> {
            if (stage != (before == null ? Stage.NONE : before.get(danger))) {
                warnings.show(player, danger, stage);
            }
        });
    }

    private Set<Affliction> afflictions(Meters meters) {
        Set<Affliction> now = EnumSet.noneOf(Affliction.class);
        if (meters.passedOut()) {
            now.add(Affliction.PASSED_OUT);
        }
        for (Danger danger : dangers) {
            if (meters.stage(danger) == Stage.HARM) {
                danger.effect()
                        .filter(effect -> effect != Affliction.PASSED_OUT)
                        .ifPresent(now::add);
            }
        }
        return now;
    }
}
