package net.ofatech.multiversaltale.domain.ports.place;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;

public interface LaunchBaseStore {

    /** False if the saved bases cannot be read: nothing may then be placed or removed. */
    boolean readable();

    List<LaunchBase> all();

    /** Adds it, or replaces the one with its id. False if it could not be saved, and then nothing changed. */
    boolean keep(LaunchBase base);

    boolean forget(String id);
}
