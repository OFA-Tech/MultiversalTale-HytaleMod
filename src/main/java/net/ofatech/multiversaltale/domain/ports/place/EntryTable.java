package net.ofatech.multiversaltale.domain.ports.place;

import java.util.Collection;
import net.ofatech.multiversaltale.domain.event.Subscription;

/** Entries of several mods, with one winner for each id whatever the loading order. */
public interface EntryTable<T> {

    /** @return close it to take the entry out again; the next mod in line then takes over */
    Subscription put(String modId, int priority, T entry);

    /** The winners. */
    Collection<T> all();
}
