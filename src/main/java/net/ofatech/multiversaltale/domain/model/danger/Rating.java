package net.ofatech.multiversaltale.domain.model.danger;

/** How a race stands up to one danger. */
public enum Rating {
    IMMUNE(0),
    RESISTANT(0.5),
    NORMAL(1),
    WEAK(2),
    /** Not harmed, and HelixCore may turn the exposure into a power. */
    STRONGER(0);

    final double factor;

    Rating(double factor) {
        this.factor = factor;
    }
}
