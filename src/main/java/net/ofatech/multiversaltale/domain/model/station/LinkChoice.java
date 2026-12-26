package net.ofatech.multiversaltale.domain.model.station;

/**
 * A body a station can follow.
 *
 * @param body its id
 * @param km from the station now
 */
public record LinkChoice(String body, double km) {}
