package net.ofatech.multiversaltale.domain.model.danger;

/**
 * One danger for one player at the last look.
 *
 * @param level how full its meter is, from 0 to 1
 * @param speed how fast it fills, 1 as its sheet says and 0 while it does not
 */
public record DangerNow(Stage stage, double level, double speed) {}
