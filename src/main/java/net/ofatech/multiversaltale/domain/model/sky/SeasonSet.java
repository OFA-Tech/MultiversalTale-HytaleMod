package net.ofatech.multiversaltale.domain.model.sky;

import java.util.List;

/**
 * The seasons of a year, in their order.
 *
 * @param id like mod:name
 */
public record SeasonSet(String id, List<Season> seasons) {

    /** @throws IllegalArgumentException if a value is wrong */
    public SeasonSet {
        seasons = List.copyOf(seasons);
        Check.id(id, "id");
        Check.that(!seasons.isEmpty(), "seasons is empty");
        Check.that(
                seasons.stream().map(Season::id).distinct().count() == seasons.size(), "seasons has the same id twice");
        Check.that(
                Double.isFinite(seasons.stream().mapToDouble(Season::share).sum()),
                "seasons have shares too big to add up");
    }

    /**
     * @param yearPart how much of the year is over, from 0 to just below 1
     */
    public Current at(double yearPart) {
        double total = seasons.stream().mapToDouble(Season::share).sum();
        double passed = 0;
        double start = 0;
        for (Season season : seasons.subList(0, seasons.size() - 1)) {
            passed += season.share();
            double end = passed / total;
            if (yearPart < end) {
                return new Current(season, start, end);
            }
            start = end;
        }
        return new Current(seasons.getLast(), start, 1);
    }

    /**
     * @param start the part of the year at which it begins
     * @param end the part of the year at which the next one begins
     */
    public record Current(Season season, double start, double end) {}
}
