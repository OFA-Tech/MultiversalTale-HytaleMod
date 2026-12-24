package net.ofatech.multiversaltale.domain.ports.place;

/** Tells a world from another one that had the same name before. */
public interface WorldIds {

    /** Stays the same for as long as the world exists. Only for open worlds. */
    String id(String world);

    /** Whether that world was deleted or made again. False for one that is only closed. */
    boolean gone(String world, String id);
}
