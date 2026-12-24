package net.ofatech.multiversaltale.domain.model.danger;

import java.util.EnumMap;
import java.util.Map;

/**
 * How far each danger has come for one player.
 *
 * @param levels from 0 to 1; a danger that is not listed is at 0
 */
public record Meters(Map<Danger, Double> levels, boolean passedOut) {

    public static final Meters EMPTY = new Meters(Map.of(), false);

    /** A meter empties this many times as fast as a human's fills. */
    private static final double REST = 2;

    private static final double SOON = 0.75;
    private static final double WAKES_UP = 0.5;

    /** Many small steps never add up to exactly 1. */
    private static final double ROUNDING = 1e-9;

    /** @param harm share of full health to take; only dangers that take some are listed */
    public record Step(Meters meters, Map<Danger, Double> harm) {}

    public double of(Danger danger) {
        return levels.getOrDefault(danger, 0.0);
    }

    public Stage stage(Danger danger) {
        double level = of(danger);
        if (level >= 1) {
            return Stage.HARM;
        }
        // Pressure goes from the first sign to passing out in seconds, so it has no warning in between.
        if (danger != Danger.PRESSURE && level >= SOON - ROUNDING) {
            return Stage.SOON;
        }
        return level > 0 && level >= danger.firstSign - ROUNDING ? Stage.FIRST_SIGN : Stage.NONE;
    }

    /** @param factors from {@link Exposure#factors}; a danger that is not listed does not act */
    public Step after(Map<Danger, Double> factors, double seconds) {
        Map<Danger, Double> next = new EnumMap<>(Danger.class);
        Map<Danger, Double> harm = new EnumMap<>(Danger.class);
        move(Danger.PRESSURE, factors.getOrDefault(Danger.PRESSURE, 0.0), seconds, next, harm);
        move(Danger.RADIATION, factors.getOrDefault(Danger.RADIATION, 0.0), seconds, next, harm);

        double heating = factors.getOrDefault(Danger.HEAT, 0.0) - factors.getOrDefault(Danger.COLD, 0.0);
        Danger rising = heating >= 0 ? Danger.HEAT : Danger.COLD;
        Danger falling = heating >= 0 ? Danger.COLD : Danger.HEAT;
        double fallSpeed = (Math.abs(heating) + REST) / falling.secondsToFull;
        double fallTime = Math.min(seconds, of(falling) / fallSpeed);
        put(next, falling, of(falling) - fallTime * fallSpeed);
        // The rising meter waits until the other one is gone.
        move(rising, Math.abs(heating), heating == 0 ? seconds : seconds - fallTime, next, harm);

        double pressure = next.getOrDefault(Danger.PRESSURE, 0.0);
        boolean out = pressure >= 1 || passedOut && pressure > WAKES_UP + ROUNDING;
        return new Step(new Meters(next, out), harm);
    }

    private void move(
            Danger danger, double factor, double seconds, Map<Danger, Double> next, Map<Danger, Double> harm) {
        double level = of(danger);
        if (factor <= 0) {
            put(next, danger, level - seconds * REST / danger.secondsToFull);
            return;
        }
        double speed = factor / danger.secondsToFull;
        put(next, danger, level + seconds * speed);
        double secondsFull = seconds - (1 - level) / speed;
        if (danger.harmPerSecond > 0 && secondsFull > ROUNDING) {
            harm.put(danger, secondsFull * danger.harmPerSecond * factor);
        }
    }

    private static void put(Map<Danger, Double> levels, Danger danger, double level) {
        if (level > ROUNDING) {
            levels.put(danger, level > 1 - ROUNDING ? 1 : level);
        }
    }
}
