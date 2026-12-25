package net.ofatech.multiversaltale.fakes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;

public final class FakeWorldClocks implements WorldClocks {

    public LocalDateTime main;
    public double mainDaySeconds = 2880;
    public OptionalDouble mainSpeed = OptionalDouble.empty();
    public String broken = "";
    public String unreadable = "";
    public final Map<String, Boolean> stopped = new HashMap<>();
    public final Map<String, LocalDateTime> times = new HashMap<>();
    public final Map<String, OptionalDouble> days = new HashMap<>();
    public final List<String> corrected = new ArrayList<>();

    @Override
    public Optional<LocalDateTime> mainTime() {
        return Optional.ofNullable(main);
    }

    @Override
    public double mainDaySeconds() {
        return mainDaySeconds;
    }

    @Override
    public double mainSpeed() {
        return mainSpeed.orElse(86_400 / mainDaySeconds);
    }

    @Override
    public void setStopped(String world, boolean stop) {
        stopped.put(world, stop);
    }

    @Override
    public Optional<LocalDateTime> time(String world) {
        if (world.equals(unreadable)) {
            throw new IllegalStateException("unreadable");
        }
        return Optional.ofNullable(times.get(world));
    }

    public final Map<String, net.ofatech.multiversaltale.domain.model.place.Vec> suns = new HashMap<>();

    @Override
    public Optional<net.ofatech.multiversaltale.domain.model.place.Vec> toSun(String world) {
        return Optional.ofNullable(suns.get(world));
    }

    @Override
    public void setDay(String world, OptionalDouble seconds) {
        if (world.equals(broken)) {
            throw new IllegalStateException("broken");
        }
        days.put(world, seconds);
    }

    @Override
    public void setTime(String world, LocalDateTime time) {
        times.put(world, time);
        corrected.add(world);
    }
}
