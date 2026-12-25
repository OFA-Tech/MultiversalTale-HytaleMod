package net.ofatech.multiversaltale.domain.ports.place;

import net.ofatech.multiversaltale.domain.model.danger.SuitKind;

/** Where the suits of all mods are told apart. */
public interface SuitTables {

    EntryTable<SuitKind> suits();
}
