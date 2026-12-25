package net.ofatech.multiversaltale.domain.model.space;

import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * What a player's Space page shows.
 *
 * @param meters how full each danger's meter is, from 0 to 1, by the danger's id
 * @param gasPercent of the worn suit; empty without one
 * @param speed blocks/s; empty unless floating
 * @param distance blocks to the last foothold; empty unless floating and there was one
 */
public record SpaceState(
        Map<String, Double> meters, OptionalInt gasPercent, OptionalDouble speed, OptionalDouble distance) {}
