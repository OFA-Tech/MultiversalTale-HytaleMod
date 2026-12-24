package net.ofatech.multiversaltale.domain.model.danger;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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
        if (danger.texts().soon().isPresent() && level >= SOON - ROUNDING) {
            return Stage.SOON;
        }
        return level > 0 && level >= danger.firstSign() - ROUNDING ? Stage.FIRST_SIGN : Stage.NONE;
    }

    /**
     * @param dangers all there are; meters of others end
     * @param factors from {@link Exposure#factors}; a danger that is not listed does not act
     */
    public Step after(Collection<Danger> dangers, Map<Danger, Double> factors, double seconds) {
        Map<Danger, Double> next = new HashMap<>();
        Map<Danger, Double> harm = new HashMap<>();
        Set<Danger> done = new HashSet<>();
        for (Danger danger : dangers) {
            // A danger without a meter of ours: Hytale's breath bar shows it.
            if (done.contains(danger) || danger.secondsToFull() == 0) {
                continue;
            }
            Optional<Danger> other = danger.opposite()
                    .flatMap(id -> dangers.stream()
                            .filter(each -> each.id().equals(id)
                                    && each.secondsToFull() > 0
                                    && !each.equals(danger)
                                    && !done.contains(each))
                            .findFirst());
            done.add(danger);
            if (other.isEmpty()) {
                move(danger, factors.getOrDefault(danger, 0.0), seconds, next, harm);
                continue;
            }
            done.add(other.get());
            oppose(danger, other.get(), factors, seconds, next, harm);
        }
        boolean out = dangers.stream()
                .filter(danger -> danger.effect().equals(Optional.of(Affliction.PASSED_OUT)))
                .mapToDouble(danger -> next.getOrDefault(danger, 0.0))
                .anyMatch(level -> level >= 1 || passedOut && level > WAKES_UP + ROUNDING);
        return new Step(new Meters(next, out), harm);
    }

    /** Two dangers that undo each other: only what one has over the other acts. */
    private void oppose(
            Danger one,
            Danger two,
            Map<Danger, Double> factors,
            double seconds,
            Map<Danger, Double> next,
            Map<Danger, Double> harm) {
        double over = factors.getOrDefault(one, 0.0) - factors.getOrDefault(two, 0.0);
        Danger rising = over >= 0 ? one : two;
        Danger falling = over >= 0 ? two : one;
        double fallSpeed = (Math.abs(over) + REST) / falling.secondsToFull();
        double fallTime = Math.min(seconds, of(falling) / fallSpeed);
        put(next, falling, of(falling) - fallTime * fallSpeed);
        // The rising meter waits until the other one is gone.
        move(rising, Math.abs(over), over == 0 ? seconds : seconds - fallTime, next, harm);
    }

    private void move(
            Danger danger, double factor, double seconds, Map<Danger, Double> next, Map<Danger, Double> harm) {
        double level = of(danger);
        if (factor <= 0) {
            put(next, danger, level - seconds * REST / danger.secondsToFull());
            return;
        }
        double speed = factor / danger.secondsToFull();
        put(next, danger, level + seconds * speed);
        double secondsFull = seconds - (1 - level) / speed;
        if (danger.harmPerSecond() > 0 && secondsFull > ROUNDING) {
            harm.put(danger, secondsFull * danger.harmPerSecond() * factor);
        }
    }

    private static void put(Map<Danger, Double> levels, Danger danger, double level) {
        if (level > ROUNDING) {
            levels.put(danger, level > 1 - ROUNDING ? 1 : level);
        }
    }
}
