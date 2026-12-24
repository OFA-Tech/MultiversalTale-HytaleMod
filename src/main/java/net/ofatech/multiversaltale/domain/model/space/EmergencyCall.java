package net.ofatech.multiversaltale.domain.model.space;

import java.util.OptionalInt;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/**
 * What the people who are called learn about the caller.
 *
 * @param gasPercent empty without a suit
 * @param speed blocks/s
 */
public record EmergencyCall(PlayerId caller, PlaceSheet place, Spot at, OptionalInt gasPercent, double speed) {}
