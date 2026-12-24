package net.ofatech.multiversaltale.domain.model.place;

/**
 * What is around one player's head.
 *
 * @param pressure Pa
 */
public record Surroundings(Fact<Double> pressure, Air air) {}
