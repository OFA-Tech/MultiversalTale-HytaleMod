package net.ofatech.multiversaltale.fakes;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;

public final class FakePlaceSettings implements PlaceSettings {

    public final List<Runnable> listeners = new ArrayList<>();
    private final Map<Danger, Double> speeds = new EnumMap<>(Danger.class);

    public void speed(Danger danger, double speed) {
        speeds.put(danger, speed);
        listeners.forEach(Runnable::run);
    }

    @Override
    public double speed(Danger danger) {
        return speeds.getOrDefault(danger, 0.0);
    }

    @Override
    public Subscription onDangerChange(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }
}
