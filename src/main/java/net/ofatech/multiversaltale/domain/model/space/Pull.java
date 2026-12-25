package net.ofatech.multiversaltale.domain.model.space;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.sciencecore.domain.science.Calculations;

/**
 * A planet or moon that is open to the player.
 *
 * @param radius blocks
 * @param surface blocks/s2 at its surface; 0 when its gravity is unknown
 */
public record Pull(Vec centre, double radius, double surface) {

    /** In radii from the centre. Beyond it nothing pulls, so there are safe places to wait. */
    public static final double REACH = 8;

    /**
     * @param openPlaces gravity of a place by id; empty when the place is closed to this player, for whatever reason, so
     *     that it neither pulls them nor stands in their way
     */
    public static List<Pull> of(List<Body> bodies, Function<String, Optional<Fact<Double>>> openPlaces) {
        List<Pull> pulls = new ArrayList<>();
        for (Body body : bodies) {
            openPlaces
                    .apply(body.place())
                    .map(gravity -> gravity instanceof Fact.Known<Double> known ? known.value() : 0.0)
                    .ifPresent(surface -> pulls.add(new Pull(body.position(), body.radius(), surface)));
        }
        return List.copyOf(pulls);
    }

    /** Whether nothing of these bodies, open or closed, could pull or hold someone there. */
    public static boolean clearOfAll(Vec spot, List<Body> bodies) {
        return bodies.stream().allMatch(body -> body.position().minus(spot).length() > REACH * body.radius());
    }

    public static Vec total(List<Pull> pulls, Vec spot) {
        Vec total = Vec.ZERO;
        for (Pull pull : pulls) {
            total = total.plus(pull.at(spot));
        }
        return total;
    }

    /** Weaker with the square of the distance outside, and in a straight line down to nothing inside. */
    public Vec at(Vec spot) {
        Vec down = centre.minus(spot);
        double distance = down.length();
        double radii = distance / radius;
        if (radii > REACH) {
            return Vec.ZERO;
        }
        // Inside a body the pull falls to nothing at its centre: our rule, not a law ScienceCore has.
        return down.withLength(
                radii >= 1 && surface > 0
                        ? Calculations.get().gravity().atDistance(surface, radius, distance)
                        : surface * Math.min(radii, 1));
    }
}
