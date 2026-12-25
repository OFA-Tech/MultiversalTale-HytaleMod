package net.ofatech.multiversaltale.domain.model.space;

import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * Whether the gas is enough for the cheapest straight trip back, fighting every pull on the way.
 *
 * @param gasNeeded seconds of breathing; 0 unless the answer is {@link Answer#ENOUGH} or {@link Answer#NOT_ENOUGH}
 */
public record WayBack(Answer answer, double gasNeeded) {

    public enum Answer {
        ENOUGH,
        NOT_ENOUGH,
        /** A planet or moon is in the way. */
        BLOCKED,
        NO_HOME
    }

    /** Points along the way where the pull is looked at. */
    private static final int SAMPLES = 256;

    private static final double ROUNDING = 1e-6;

    /** @param home where the player last stood or was aboard */
    public static WayBack of(Drift drift, Optional<Vec> home, List<Pull> pulls, double gas) {
        if (home.isEmpty()) {
            return new WayBack(Answer.NO_HOME, 0);
        }
        Vec way = home.get().minus(drift.position());
        if (inTheWay(drift.position(), home.get(), pulls).isPresent()) {
            return new WayBack(Answer.BLOCKED, 0);
        }
        double needed = cheapest(drift, way, pulls);
        return new WayBack(gas + ROUNDING >= needed ? Answer.ENOUGH : Answer.NOT_ENOUGH, needed);
    }

    public static Optional<Pull> inTheWay(Vec from, Vec home, List<Pull> pulls) {
        return pulls.stream()
                .filter(pull -> blocks(pull, from, home.minus(from)))
                .findFirst();
    }

    /** Whether this push would spend the gas that is needed to get back. */
    public static boolean asksFirst(Drift now, Drift pushed, Optional<Vec> home, List<Pull> pulls, double gas) {
        return of(now, home, pulls, gas).answer() == Answer.ENOUGH
                && of(pushed, home, pulls, gas - Suit.PUSH_GAS).answer() == Answer.NOT_ENOUGH;
    }

    private static double cheapest(Drift drift, Vec way, List<Pull> pulls) {
        double distance = way.length();
        if (distance < ROUNDING) {
            return pushes(drift.speed().length()) * Suit.PUSH_GAS;
        }
        double pullAlongTheWay = 0;
        for (int i = 0; i < SAMPLES; i++) {
            Vec spot = drift.position().plus(way.times((i + 0.5) / SAMPLES));
            pullAlongTheWay += Pull.total(pulls, spot).length() * distance / SAMPLES;
        }
        double cheapest = Double.POSITIVE_INFINITY;
        for (double speed = Drift.PUSH; speed <= Drift.TOP_SPEED; speed += Drift.PUSH) {
            double turn = way.withLength(speed).minus(drift.speed()).length();
            double pushes = pushes(turn) + pushes(speed) + pushes(pullAlongTheWay / speed);
            cheapest = Math.min(cheapest, pushes * Suit.PUSH_GAS + distance / speed);
        }
        return cheapest;
    }

    private static double pushes(double change) {
        return Math.ceil(change / Drift.PUSH - ROUNDING);
    }

    private static boolean blocks(Pull pull, Vec from, Vec way) {
        Vec toCentre = pull.centre().minus(from);
        double share = way.length() == 0 ? 0 : Math.clamp(toCentre.dot(way) / way.dot(way), 0.0, 1.0);
        return toCentre.minus(way.times(share)).length() < pull.radius();
    }
}
