package net.ofatech.multiversaltale.domain.model.danger;

import java.util.Map;

/**
 * What a player wears against the dangers.
 *
 * @param covers share of each danger it stops, from 0 to 1, by the danger's id
 * @param gas seconds of breathing left
 * @param capacity seconds of breathing when full
 * @param thrusters whether it can push
 */
public record Suit(Map<String, Double> covers, double gas, double capacity, boolean thrusters) {

    public static final Suit NONE = new Suit(Map.of(), 0, 0, false);

    /** Seconds of breathing in a full basic suit. */
    public static final double BASIC_GAS = 600;

    /** Seconds of breathing that one push of the thrusters costs. */
    public static final double PUSH_GAS = 10;

    /** Seconds of breathing that a suit takes in each second where there is air. A game rule. */
    private static final double REFILL = 10;

    /** What the basic suit covers. */
    static final Map<String, Double> BASIC_COVERS = Map.of(
            Danger.PRESSURE.id(), 1.0,
            Danger.AIR.id(), 1.0,
            Danger.COLD.id(), 1.0,
            Danger.HEAT.id(), 1.0,
            Danger.RADIATION.id(), 0.5);

    public static Suit basic(double gas) {
        return new Suit(BASIC_COVERS, gas, BASIC_GAS, true);
    }

    /** Gas left, from 0 to 100. */
    public int percent() {
        return capacity > 0 ? (int) (100 * gas / capacity) : 0;
    }

    public boolean canPush() {
        return thrusters && gas >= PUSH_GAS;
    }

    /** Only when {@link #canPush()}. */
    public Suit afterPush() {
        return afterBreathing(PUSH_GAS);
    }

    public Suit refilled(double seconds) {
        return new Suit(covers, Math.min(capacity, gas + seconds * REFILL), capacity, thrusters);
    }

    public Suit afterBreathing(double seconds) {
        return new Suit(covers, Math.max(0, gas - seconds), capacity, thrusters);
    }

    /** Without gas there is nothing to breathe and nothing to hold the pressure. */
    public double cover(Danger danger) {
        return danger.needsGas() && gas <= 0 ? 0 : covers.getOrDefault(danger.id(), 0.0);
    }
}
