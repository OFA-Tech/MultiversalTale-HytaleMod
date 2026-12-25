package net.ofatech.multiversaltale.domain.ports.place;

import net.ofatech.multiversaltale.domain.model.danger.Zone;

/** Where the zones of all mods come together. */
@FunctionalInterface
public interface ZoneTables {

    EntryTable<Zone> zones();
}
