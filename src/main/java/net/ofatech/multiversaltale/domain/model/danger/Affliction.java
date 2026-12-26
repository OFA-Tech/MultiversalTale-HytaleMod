package net.ofatech.multiversaltale.domain.model.danger;

/** What a danger does to a player besides taking health. */
public enum Affliction {
    /** Cannot move, use items or attack. */
    PASSED_OUT,
    SLOWED,
    NOT_HEALING,
    BURNING
}
