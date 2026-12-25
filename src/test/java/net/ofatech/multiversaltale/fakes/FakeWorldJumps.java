package net.ofatech.multiversaltale.fakes;

import java.util.HashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.ports.place.WorldJumps;

public final class FakeWorldJumps implements WorldJumps {

    public final Map<String, Double> scales = new HashMap<>();

    public boolean released;

    @Override
    public void release() {
        released = true;
    }

    @Override
    public void set(String world, double speedScale) {
        scales.put(world, speedScale);
    }
}
