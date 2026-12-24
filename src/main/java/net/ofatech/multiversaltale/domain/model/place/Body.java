package net.ofatech.multiversaltale.domain.model.place;

/**
 * A planet or moon seen from open space.
 *
 * @param place id of the place it leads to, which may be missing on this server
 * @param radius blocks
 */
public record Body(String place, Vec position, double radius) {}
