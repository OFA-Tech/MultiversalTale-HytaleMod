package net.ofatech.multiversaltale.fakes;

import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.ports.game.Breathing;

public final class FakeBreathing implements Breathing {

    public Predicate<Breather> stopped = breather -> false;
    public int askedAgain;

    @Override
    public void stopWhere(Predicate<Breather> noAir) {
        stopped = noAir;
    }

    @Override
    public void askAgain() {
        askedAgain++;
    }
}
