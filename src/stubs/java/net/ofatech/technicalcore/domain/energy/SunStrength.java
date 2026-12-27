package net.ofatech.technicalcore.domain.energy;

@FunctionalInterface
public interface SunStrength {

    double of(String world);

    default boolean alwaysDay(String world) {
        return false;
    }
}
