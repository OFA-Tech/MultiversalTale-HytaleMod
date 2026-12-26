package net.ofatech.multiversaltale.domain.ports.place;

/** How high players jump in each world, and from which speed a landing hurts. May be used from any thread. */
public interface WorldJumps {

    /** How much faster than Hytale's a jump starts in this world; 1 while the world has no rules of ours. */
    double scale(String world);

    /** @param speedScale of Hytale's jump speed and of its landing speeds, always both; 1 for Hytale's own */
    void set(String world, double speedScale);

    /** No saved world keeps anything of ours: called when the server or the mod stops. Nothing is set after it. */
    void release();
}
