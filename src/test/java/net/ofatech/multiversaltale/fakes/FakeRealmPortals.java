package net.ofatech.multiversaltale.fakes;

import java.util.Optional;
import java.util.function.BiConsumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.RealmPortals;

/** Captures the {@link RealmPortals} actions so a test can drive them directly. */
public final class FakeRealmPortals implements RealmPortals {

    public RealmPortals.RealmEnter enter = (player, id, spot) -> {};
    public BiConsumer<PlayerId, Optional<Spot>> leave = (player, spot) -> {};

    @Override
    public void onEnterRealm(RealmPortals.RealmEnter entered) {
        enter = entered;
    }

    @Override
    public void onLeaveRealm(BiConsumer<PlayerId, Optional<Spot>> left) {
        leave = left;
    }
}
