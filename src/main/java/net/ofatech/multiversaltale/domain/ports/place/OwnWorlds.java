package net.ofatech.multiversaltale.domain.ports.place;

/** Tells the worlds we made for places from all others, also when the place has no sheet any more. */
@FunctionalInterface
public interface OwnWorlds {

    boolean made(String world);
}
