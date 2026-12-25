package net.ofatech.multiversaltale.domain.ports.game;

/** Hytale's crop growth, which the seasons speed up or slow down. */
public interface Crops {

    /** From now on, what Hytale works out for a crop under the open sky is multiplied by {@code growth}. */
    void follow(Growth growth);

    /** Gives growth back to Hytale. */
    void release();

    @FunctionalInterface
    interface Growth {

        /**
         * For a crop of this world that last grew {@code days} game days ago. Asked on that world's thread.
         */
        double of(String world, double days);
    }
}
