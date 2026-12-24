package net.ofatech.multiversaltale.api;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/**
 * How strong a danger is at a spot, for reactors, rooms, items and addons' own dangers. Offer it through ControlCore's links.
 * The answers of all mods are added up, to 1 at most. Asked every second on the thread of the player's world. A source
 * that throws or takes over 10 ms five times in a row is not asked again until a restart, or until a new object is
 * offered.
 */
@FunctionalInterface
public interface DangerSource {

    /**
     * @param danger id of the danger
     * @param spot where the player's head is
     * @return from 0 to 1; 0 for dangers and spots that are not yours
     */
    double strength(String danger, PlayerId player, Spot spot);
}
