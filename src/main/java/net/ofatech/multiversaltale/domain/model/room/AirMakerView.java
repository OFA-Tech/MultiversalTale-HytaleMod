package net.ofatech.multiversaltale.domain.model.room;

/**
 * What the page of an Air Maker shows, in the player's language.
 *
 * @param size of the room and the limit, or empty while no room is known
 * @param on whether the switch would turn it off
 * @param maySwitch whether this player may use the switch
 * @param hasWay whether there is a way to the hole to show
 * @param note the answer to the last click
 * @param gone the machine is not there any more, so the page closes
 */
public record AirMakerView(
        String state,
        String size,
        boolean on,
        String switchLabel,
        boolean maySwitch,
        boolean hasWay,
        String note,
        boolean gone) {}
