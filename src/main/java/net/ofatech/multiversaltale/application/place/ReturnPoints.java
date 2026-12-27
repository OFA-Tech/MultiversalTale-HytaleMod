package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.ReturnStore;

/** Where each player left an ordinary world for a place. Kept until they are in an ordinary world again. */
@AutoService(FeatureModule.class)
public final class ReturnPoints implements FeatureModule {

    private final Places places;
    private final Bodies bodies;
    private final OwnWorlds ownWorlds;

    /** Players whose point is saved while they still stand in the world they are leaving. */
    private final Set<PlayerId> leaving = ConcurrentHashMap.newKeySet();

    /** Players known to have no point, so the store is not asked every second. */
    private final Set<PlayerId> without = ConcurrentHashMap.newKeySet();

    private volatile ReturnStore store;
    private Predicate<PlayerId> isDueToEnterRealm = player -> false;
    private Subscription goneOffline = () -> {};

    public ReturnPoints(Places places, Bodies bodies, OwnWorlds ownWorlds) {
        this.places = places;
        this.bodies = bodies;
        this.ownWorlds = ownWorlds;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
        goneOffline = context.events().subscribe(PlayerLeft.class, event -> {
            leaving.remove(event.player().id());
            without.remove(event.player().id());
        });
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(ReturnStore.class).ifPresent(found -> store = found);
    }

    @Override
    public void shutdown() {
        goneOffline.close();
        store = null;
    }

    void keepForDeathTrips(Predicate<PlayerId> due) {
        isDueToEnterRealm = due;
    }

    /** Call right before a trip to a place. The trip must not start if this is false. */
    boolean leave(PlayerId player, Spot from) {
        ReturnStore now = store;
        if (now == null) {
            return false;
        }
        if (atPlace(from.world())) {
            return true;
        }
        leaving.add(player);
        without.remove(player);
        if (now.save(player, from)) {
            return true;
        }
        leaving.remove(player);
        return false;
    }

    /** Call when a trip failed after {@link #leave}. */
    void stayed(PlayerId player) {
        leaving.remove(player);
    }

    void restore(PlayerId player, Optional<Spot> previous) {
        ReturnStore now = store;
        if (now != null) {
            if (previous.isPresent()) {
                now.save(player, previous.get());
            } else {
                now.erase(player);
            }
        }
    }

    /** The way back failed and the player lands in some other world: keep the point until they leave the server. */
    void keep(PlayerId player) {
        leaving.add(player);
    }

    Optional<Spot> of(PlayerId player) {
        ReturnStore now = store;
        return now == null ? Optional.empty() : now.find(player);
    }

    /** A place whose sheet is gone still counts, or its players would lose their way back. */
    boolean atPlace(String world) {
        return places.in(world).isPresent() || ownWorlds.made(world);
    }

    private void turn(LivingBody body) {
        ReturnStore now = store;
        PlayerId player = body.player();
        if (now == null) {
            return;
        }
        if (atPlace(body.head().world())) {
            leaving.remove(player);
        } else if (!leaving.contains(player) && !isDueToEnterRealm.test(player) && without.add(player)) {
            now.erase(player);
        }
    }
}
