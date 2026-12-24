package net.ofatech.multiversaltale.domain.ports.place;

import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;

/** Where the sky entries of all mods come together. */
public interface SkyTables {

    EntryTable<SkyEvent> events();

    EntryTable<SeasonSet> seasons();
}
