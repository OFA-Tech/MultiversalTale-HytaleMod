package net.ofatech.multiversaltale.domain.model.place;

/** How a trip to a place or back ended. Only {@link #ARRIVED} moved the player. */
public enum TripEnd {
    ARRIVED,
    UNKNOWN_PLACE,
    NOT_ALLOWED,
    /** The player was told which dangers they are not protected from. Trying again answers. */
    ASKED,
    ALREADY_THERE,
    ALREADY_IN_SPACE,
    NOT_AWAY,
    IN_FIGHT,
    STRANDED,
    /** A ghost goes nowhere. */
    GHOST,
    /** Whoever watches a realm goes nowhere until they stop. */
    WATCHING,
    /** Only players in space can go back as survivors. */
    NOT_IN_SPACE,
    /** The survivor has to wait longer. */
    NOT_YET,
    ALREADY_TRAVELLING,
    TOO_SOON,
    UNAVAILABLE,
    STILL_OPENING,
    NO_SAFE_SPOT,
    NOT_SAVED,
    FAILED,
    /** Another mod said no; see {@code PlaceEntering}. */
    REFUSED,
    LEFT
}
