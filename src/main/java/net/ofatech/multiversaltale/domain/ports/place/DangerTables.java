package net.ofatech.multiversaltale.domain.ports.place;

import net.ofatech.multiversaltale.domain.model.danger.Danger;

/** Where the dangers of all mods come together. */
@FunctionalInterface
public interface DangerTables {

    EntryTable<Danger> dangers();
}
