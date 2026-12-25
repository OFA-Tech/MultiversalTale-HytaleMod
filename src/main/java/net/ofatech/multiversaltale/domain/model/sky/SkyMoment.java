package net.ofatech.multiversaltale.domain.model.sky;

/** When a {@link SkyEvent} can come. */
public enum SkyMoment {
    SOLAR_ECLIPSE,
    LUNAR_ECLIPSE,
    /** The night whose midnight is closest to the full moon. */
    FULL_MOON,
    NEW_MOON,
    NIGHT,
    /** Only when somebody starts it. */
    NEVER,
    /** Once a game day, at a time drawn from the world's seed. */
    ANY_TIME
}
