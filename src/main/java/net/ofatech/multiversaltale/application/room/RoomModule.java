package net.ofatech.multiversaltale.application.room;

import com.google.auto.service.AutoService;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.place.Arrivals;
import net.ofatech.multiversaltale.application.place.PlaceAir;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.RoomWarnings;

/** Connects rooms to the players in them. */
@AutoService(FeatureModule.class)
public final class RoomModule implements FeatureModule {

    /** A machine that is off has minutes left, which is no reason to warn yet. */
    private static final int WARN_SECONDS = 10;

    private final Rooms rooms;
    private final PlaceAir air;
    private final Arrivals arrivals;
    private final Bodies bodies;

    private final Map<PlayerId, Air> lastAir = new ConcurrentHashMap<>();
    private final Set<PlayerId> warned = ConcurrentHashMap.newKeySet();
    private volatile RoomWarnings warnings;
    private Subscription goneOffline = () -> {};

    public RoomModule(Rooms rooms, PlaceAir air, Arrivals arrivals, Bodies bodies) {
        this.rooms = rooms;
        this.air = air;
        this.arrivals = arrivals;
        this.bodies = bodies;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
        goneOffline = context.events()
                .subscribe(PlayerLeft.class, event -> forget(event.player().id()));
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(RoomWarnings.class).ifPresent(found -> warnings = found);
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> rooms.start(found, context.log()));
    }

    @Override
    public void shutdown() {
        goneOffline.close();
        rooms.stop();
        warnings = null;
    }

    private void turn(LivingBody body) {
        PlayerId player = body.player();
        rooms.playerAt(player, body.head());
        Air now = air.around(player, body.head()).air();
        Air before = lastAir.put(player, now);
        if (before != null && before != now) {
            body.askBreathAgain();
        }
        warn(player, rooms.ending(body.head()).filter(end -> end.secondsLeft() <= WARN_SECONDS));
    }

    private void warn(PlayerId player, Optional<RoomEnd> end) {
        RoomWarnings shown = warnings;
        if (shown == null) {
            return;
        }
        if (end.isPresent()) {
            warned.add(player);
            shown.show(player, end.get());
        } else if (warned.remove(player)) {
            shown.hide(player);
        }
    }

    private void forget(PlayerId player) {
        rooms.playerLeft(player);
        arrivals.left(player);
        lastAir.remove(player);
        warned.remove(player);
    }
}
