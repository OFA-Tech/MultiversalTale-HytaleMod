package net.ofatech.multiversaltale.domain.model.place;

/** A place where the sky stays fixed at one point of the day, whatever the world clock shows. */
public enum FixedSky {

    /** Eternal day: day progress {@code 0.5}, noon. */
    DAY(0.5),

    /** Eternal night: day progress {@code 0.0}, midnight. */
    NIGHT(0.0);

    /** Share of one day: {@code 0} at midnight, {@code 0.5} at noon. */
    private final double progress;

    FixedSky(double progress) {
        this.progress = progress;
    }

    /** Share of one day: {@code 0} at midnight, {@code 0.5} at noon. */
    public double progress() {
        return progress;
    }
}
