package net.ofatech.multiversaltale.domain.model.place;

import java.util.Map;

/** Whether a human can breathe somewhere. Unknown is an answer of its own: it is neither safe nor deadly. */
public enum Air {
    BREATHABLE,
    NOT_BREATHABLE,
    UNKNOWN;

    /** Pa of oxygen a human needs, and can stand. From research/science/breathing.md, section 1. */
    private static final double LEAST_OXYGEN = 16_000;

    private static final double MOST_OXYGEN = 160_000;

    /**
     * Works out the least and the most oxygen there can be, and only decides when both give the same answer. So a
     * pressure below {@link #LEAST_OXYGEN} settles it whatever the mix is. Harmful gases are not looked at.
     */
    public static Air of(Fact<Double> pressure, Fact<Map<String, Double>> mix) {
        double leastShare = 0;
        double mostShare = 1;
        if (mix instanceof Fact.Known<Map<String, Double>> known) {
            Map<String, Double> shares = known.value();
            double listed =
                    shares.values().stream().mapToDouble(Double::doubleValue).sum();
            leastShare = shares.getOrDefault("O2", 0.0);
            mostShare = shares.getOrDefault("O2", Math.max(0, 1 - listed));
        }
        double least = 0;
        double most = mostShare == 0 ? 0 : Double.POSITIVE_INFINITY;
        if (pressure instanceof Fact.Known<Double> known) {
            least = known.value() * leastShare;
            most = known.value() * mostShare;
        }
        if (most < LEAST_OXYGEN || least > MOST_OXYGEN) {
            return NOT_BREATHABLE;
        }
        return least >= LEAST_OXYGEN && most <= MOST_OXYGEN ? BREATHABLE : UNKNOWN;
    }
}
