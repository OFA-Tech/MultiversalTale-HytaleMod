package net.ofatech.multiversaltale.domain.model.space;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * What a suit shows its wearer.
 *
 * @param speed blocks/s, only while floating
 * @param distance blocks to where the player last stood, only while floating and if there is such a place
 */
public record SuitStatus(Note note, int gasPercent, OptionalDouble speed, OptionalInt distance) {

    public enum Note {
        NONE,
        LOW,
        VERY_LOW,
        /** The last push asked for would spend the gas for the way back. */
        ASKS_AGAIN,
        CANNOT_RETURN
    }
}
