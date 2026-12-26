package net.ofatech.multiversaltale.domain.model.place;

/**
 * What the light of a star does in the vacuum of a place where nothing falls, in W/m2 where the player is: under {@code
 * cold} it is cold, from {@code heat} on the sun heats, growing to full at {@code full}, and in between is neither.
 * Shade is cold under {@code cold} only.
 */
public record Starlight(double cold, double heat, double full) {

    public static final Starlight DEFAULT = new Starlight(4_000, 9_000, 18_000);

    public Starlight {
        if (!(cold > 0 && cold <= heat && heat < full)) {
            throw new IllegalArgumentException(
                    "starlight needs 0 < cold <= heat < full, not " + cold + ", " + heat + " and " + full);
        }
    }
}
