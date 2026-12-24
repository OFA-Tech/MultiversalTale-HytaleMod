package net.ofatech.multiversaltale.domain.model.danger;

/** What can harm a player in a place. Times and harm are for a human without a suit; all are game rules. */
public enum Danger {
    PRESSURE(10, 0, 0.05),
    /** Has no meter of ours: Hytale's own breath bar is used. */
    AIR(0, 0, 0),
    COLD(60, 5 / 60.0, 0.02),
    HEAT(60, 5 / 60.0, 0.02),
    /** Takes no health: it stops natural healing. */
    RADIATION(600, 0.1, 0);

    final double secondsToFull;
    final double firstSign;
    final double harmPerSecond;

    /**
     * @param firstSign how full the meter is at the first warning
     * @param harmPerSecond share of full health, once the meter is full
     */
    Danger(double secondsToFull, double firstSign, double harmPerSecond) {
        this.secondsToFull = secondsToFull;
        this.firstSign = firstSign;
        this.harmPerSecond = harmPerSecond;
    }
}
