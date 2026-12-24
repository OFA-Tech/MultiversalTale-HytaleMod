package net.ofatech.multiversaltale.domain.model.sky;

/**
 * The season of a world at this moment.
 *
 * @param set id of the set it belongs to
 * @param day which day of the season it is, from 1
 * @param daysLeft full days after today until the next season
 */
public record SeasonNow(String set, Season season, int day, int daysLeft) {}
