package net.ofatech.multiversaltale.domain.ports.place;

/** How high players jump in each world, and from which speed a landing hurts. May be used from any thread. */
public interface WorldJumps {

    /** @param speedScale of Hytale's jump speed and of its landing speeds, always both; 1 for Hytale's own */
    void set(String world, double speedScale);
}
