package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Optional;
import java.util.OptionalInt;
import net.ofatech.multiversaltale.domain.model.place.Realism;

/**
 * What the admins' settings make of the sky.
 *
 * @param ownPictures whether players see our moon pictures instead of Hytale's five
 * @param shortYear days of a year; empty for Hytale's own calendar year
 */
public record SkyRules(Month month, boolean ownPictures, OptionalInt shortYear, EclipseRate eclipses) {

    /** @throws IllegalArgumentException if no setting makes this combination */
    public SkyRules {
        if (shortYear.isPresent() && (shortYear.getAsInt() < 8 || shortYear.getAsInt() > 364)) {
            throw new IllegalArgumentException("shortYear must be from 8 to 364 days");
        }
        boolean made = switch (month) {
            case REAL -> eclipses == EclipseRate.REAL && shortYear.isEmpty();
            case TWENTY_NINE -> ownPictures && eclipses == EclipseRate.REAL;
            case NINE -> ownPictures && eclipses == EclipseRate.OFTEN;
            case FIVE -> !ownPictures && eclipses != EclipseRate.REAL;
        };
        if (!made) {
            throw new IllegalArgumentException("no setting gives a month of " + month + " with these eclipses");
        }
    }

    /**
     * @param month what the admin chose, 29 days or 9; Hytale's pictures only fit 5, which then follows the choice in how often
     *     eclipses come
     * @param shortYear what the admin chose
     * @return empty if the sky is left to Hytale
     */
    public static Optional<SkyRules> of(Realism realism, boolean ownPictures, Month month, OptionalInt shortYear) {
        return switch (realism) {
            case OFF -> Optional.empty();
            case REAL -> Optional.of(new SkyRules(Month.REAL, ownPictures, OptionalInt.empty(), EclipseRate.REAL));
            case BALANCED ->
                Optional.of(new SkyRules(
                        ownPictures ? month : Month.FIVE, ownPictures, shortYear, rate(ownPictures, month)));
        };
    }

    private static EclipseRate rate(boolean ownPictures, Month month) {
        if (month == Month.NINE) {
            return EclipseRate.OFTEN;
        }
        return ownPictures ? EclipseRate.REAL : EclipseRate.RARE;
    }
}
