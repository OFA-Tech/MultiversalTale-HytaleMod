package net.ofatech.multiversaltale.domain.model.place;

/**
 * A planet or moon seen from open space.
 *
 * @param place id of the place it leads to, which may be missing on this server
 * @param radius blocks
 */
public record Body(String place, Vec position, double radius) {

    /** @param toSun direction with length 1 */
    public boolean shades(Vec from, Vec toSun) {
        Vec toCentre = position.minus(from);
        double ahead = toCentre.dot(toSun);
        double aside = toCentre.minus(toSun.times(ahead)).length();
        return toCentre.length() < radius || ahead > 0 && aside < radius;
    }
}
