package net.ofatech.multiversaltale.domain.model.space;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * What a suit shows its wearer.
 *
 * @param speed blocks/s, only while floating
 * @param distance blocks to where the player last stood, only while floating and if there is such a place
 * @param inTheWay name of the planet or moon between them and it, as a translation key
 */
public record SuitStatus(
        Note note, int gasPercent, OptionalDouble speed, OptionalInt distance, Optional<String> inTheWay) {

    public SuitStatus(Note note, int gasPercent, OptionalDouble speed, OptionalInt distance) {
        this(note, gasPercent, speed, distance, Optional.empty());
    }

    public enum Note {
        NONE,
        LOW,
        VERY_LOW,
        /** The last push asked for would spend the gas for the way back. */
        ASKS_AGAIN,
        CANNOT_RETURN,
        /** A planet or moon is between them and the way back. */
        IN_THE_WAY
    }
}
