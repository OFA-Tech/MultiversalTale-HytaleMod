package net.ofatech.multiversaltale.domain.model.danger;

import java.util.Map;

/**
 * What a player wears against the dangers.
 *
 * @param covers share of each danger it stops, from 0 to 1
 * @param gas seconds of breathing left
 */
public record Suit(Map<Danger, Double> covers, double gas) {

    public static final Suit NONE = new Suit(Map.of(), 0);

    /** Seconds of breathing in a full basic suit. */
    public static final double BASIC_GAS = 600;

    /** Seconds of breathing that one push of the thrusters costs. */
    public static final double PUSH_GAS = 10;

    /** Seconds of breathing that a suit takes in each second where there is air. A game rule. */
    private static final double REFILL = 10;

    public static Suit basic(double gas) {
        return new Suit(
                Map.of(
                        Danger.PRESSURE,
                        1.0,
                        Danger.AIR,
                        1.0,
                        Danger.COLD,
                        1.0,
                        Danger.HEAT,
                        1.0,
                        Danger.RADIATION,
                        0.5),
                gas);
    }

    public boolean canPush() {
        return gas >= PUSH_GAS;
    }

    /** Only when {@link #canPush()}. */
    public Suit afterPush() {
        return afterBreathing(PUSH_GAS);
    }

    public Suit refilled(double seconds) {
        return new Suit(covers, Math.min(BASIC_GAS, gas + seconds * REFILL));
    }

    public Suit afterBreathing(double seconds) {
        return new Suit(covers, Math.max(0, gas - seconds));
    }

    /** Without gas there is nothing to breathe and nothing to hold the pressure. */
    double cover(Danger danger) {
        boolean needsGas = danger == Danger.PRESSURE || danger == Danger.AIR;
        return needsGas && gas <= 0 ? 0 : covers.getOrDefault(danger, 0.0);
    }
}
