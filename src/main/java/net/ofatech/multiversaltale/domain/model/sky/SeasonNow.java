package net.ofatech.multiversaltale.domain.model.sky;

/**
 * The season of a world at this moment.
 *
 * @param set id of the set it belongs to
 * @param day which day of the season it is, from 1
 * @param daysLeft full days after today until the next season
 * @param dayOfYear which day of the world's year it is, from 1
 * @param year the number of the world's year, from 1
 */
public record SeasonNow(String set, Season season, int day, int daysLeft, int dayOfYear, long year) {}
