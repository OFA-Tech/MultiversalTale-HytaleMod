package net.ofatech.multiversaltale.fakes;

import java.util.ArrayList;
import java.util.List;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;

public final class FakePlaceSettings implements PlaceSettings {

    public final List<Runnable> listeners = new ArrayList<>();
    private boolean airDanger;

    public void airDanger(boolean on) {
        airDanger = on;
        listeners.forEach(Runnable::run);
    }

    @Override
    public boolean airDanger() {
        return airDanger;
    }

    @Override
    public Subscription onAirDangerChange(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }
}
