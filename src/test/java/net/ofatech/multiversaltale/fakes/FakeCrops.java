package net.ofatech.multiversaltale.fakes;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.ports.game.Crops;

public final class FakeCrops implements Crops {

    public Optional<Growth> followed = Optional.empty();
    public boolean released;

    @Override
    public void follow(Growth growth) {
        followed = Optional.of(growth);
    }

    @Override
    public void release() {
        released = true;
    }
}
