package net.ofatech.multiversaltale.domain.model.sky;

import java.time.LocalDateTime;

/**
 * The event a world shows at this moment.
 *
 * @param end in the world's own date and time
 * @param byHand whether somebody started it, so the orbits did not
 */
public record SkyEventNow(SkyEvent event, LocalDateTime end, boolean byHand) {}
