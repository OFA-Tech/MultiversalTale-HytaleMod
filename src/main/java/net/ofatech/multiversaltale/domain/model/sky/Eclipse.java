package net.ofatech.multiversaltale.domain.model.sky;

/**
 * Times are in days since the first midnight of the world.
 *
 * @param total the whole Moon is dark; always false for a solar one
 */
public record Eclipse(EclipseKind kind, double start, double middle, double end, boolean total) {}
