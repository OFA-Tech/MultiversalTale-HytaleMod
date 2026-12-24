package net.ofatech.multiversaltale.domain.model.room;

/** One of the cubes of 32 blocks a side that Hytale counts block changes in. */
public record Area(int x, int y, int z) {

    static final int BITS = 5;
}
