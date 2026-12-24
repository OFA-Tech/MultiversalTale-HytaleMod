package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.PlayerData;

/** Players who stay alive in space for long enough may go back to their last safe place without losing anything. */
@AutoService(FeatureModule.class)
public final class Survivors implements FeatureModule {

    /** Seconds survived, there only while the player is in space. Only turns count, so time offline does not. */
    private static final String WAITED = "space.waited";

    private final Bodies bodies;
    private final Places places;
    private final Travel travel;
    private final PlayerData data;

    private volatile PlaceSettings settings;

    public Survivors(Bodies bodies, Places places, Travel travel, PlayerData data) {
        this.bodies = bodies;
        this.places = places;
        this.travel = travel;
        this.data = data;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> settings = found);
    }

    @Override
    public void shutdown() {
        settings = null;
    }

    /** Full minutes until the player may go back, 0 if they may now. Empty for players who are not in space. */
    OptionalInt minutesLeft(PlayerId player) {
        PlaceSettings now = settings;
        Optional<String> waited = data.get(player, WAITED);
        if (now == null || waited.isEmpty()) {
            return OptionalInt.empty();
        }
        int left = Math.max(0, now.survivorWait() * 60 - seconds(waited.get()));
        return OptionalInt.of(Math.ceilDiv(left, 60));
    }

    CompletableFuture<TripEnd> goBack(PlayerId player) {
        OptionalInt left = minutesLeft(player);
        if (left.isEmpty()) {
            return CompletableFuture.completedFuture(TripEnd.NOT_IN_SPACE);
        }
        return left.getAsInt() > 0 ? CompletableFuture.completedFuture(TripEnd.NOT_YET) : travel.backAsSurvivor(player);
    }

    private void turn(LivingBody body) {
        PlayerId player = body.player();
        boolean space =
                places.in(body.head().world()).filter(PlaceSheet::floating).isPresent();
        if (body.dead() || !space) {
            data.remove(player, WAITED);
            return;
        }
        int waited = data.get(player, WAITED).map(Survivors::seconds).orElse(0);
        data.put(player, WAITED, String.valueOf(waited + 1));
    }

    private static int seconds(String saved) {
        try {
            return Integer.parseInt(saved);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
