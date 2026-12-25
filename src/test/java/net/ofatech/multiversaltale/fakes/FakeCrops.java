package net.ofatech.multiversaltale.fakes;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.ports.game.Crops;

public final class FakeCrops implements Crops {

    public Optional<Growth> followed = Optional.empty();
    public boolean released;
    public Error broken;
    public java.util.function.Consumer<Growth> onFollow = growth -> {};

    @Override
    public void follow(Growth growth) {
        followed = Optional.of(growth);
        onFollow.accept(growth);
    }

    @Override
    public void release() {
        if (broken != null) {
            throw broken;
        }
        released = true;
    }
}
