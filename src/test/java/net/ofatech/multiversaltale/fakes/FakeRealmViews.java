package net.ofatech.multiversaltale.fakes;

import java.util.ArrayList;
import java.util.List;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.RealmViews;

public class FakeRealmViews implements RealmViews {
    public Perception sight = (channel, actor, actorWorld, target, targetWorld) -> true;
    /** Viewers whose list was brought up to date; a null entry is all of them at once. */
    public final List<PlayerId> updated = new ArrayList<>();

    public boolean together;

    public Hands hands;

    @Override
    public void keepHandsOff(Hands question) {
        hands = question;
    }

    @Override
    public void separate(Perception question) {
        sight = question;
    }

    @Override
    public void update(PlayerId viewer) {
        updated.add(viewer);
    }

    @Override
    public void update() {
        updated.add(null);
    }

    @Override
    public void together() {
        together = true;
    }
}
