package net.ofatech.multiversaltale.domain.model.station;

import java.util.Optional;

/**
 * What a station would have if it followed a body, or nothing.
 *
 * @param body empty for nothing: it stays still by the Sun
 * @param sunlight W/m2 at its spot then
 * @param hit the next time a body covers it there; empty if none does in the days looked at, or hits are off
 */
public record LinkPreview(String body, double sunlight, Warmth warmth, Optional<NextHit> hit) {

    public enum Warmth {
        COLD,
        MILD,
        HOT
    }

    /**
     * @param body the one that covers it
     * @param inSeconds real seconds from now
     * @param closes false when it is too soon to warn of, so the station stays open
     */
    public record NextHit(String body, double inSeconds, boolean closes) {}
}
