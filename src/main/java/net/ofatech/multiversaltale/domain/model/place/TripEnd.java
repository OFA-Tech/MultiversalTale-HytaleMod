package net.ofatech.multiversaltale.domain.model.place;

/** How a trip to a place or back ended. Only {@link #ARRIVED} moved the player. */
public enum TripEnd {
    ARRIVED,
    UNKNOWN_PLACE,
    NOT_ALLOWED,
    ALREADY_THERE,
    NOT_AWAY,
    IN_FIGHT,
    STRANDED,
    ALREADY_TRAVELLING,
    TOO_SOON,
    UNAVAILABLE,
    STILL_OPENING,
    NO_SAFE_SPOT,
    NOT_SAVED,
    FAILED,
    LEFT
}
