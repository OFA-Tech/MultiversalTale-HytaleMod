package net.ofatech.multiversaltale.fakes;

import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.Breathing;

public final class FakeBreathing implements Breathing {

    public Predicate<Spot> stopped = spot -> false;
    public int askedAgain;

    @Override
    public void stopWhere(Predicate<Spot> noAir) {
        stopped = noAir;
    }

    @Override
    public void askAgain() {
        askedAgain++;
    }
}
