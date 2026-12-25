package net.ofatech.multiversaltale.domain.ports.place;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.danger.Zone;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;

/** Zones as texts: the admins' folder {@code zones}, and those other mods hand over. */
public interface ZoneFiles {

    List<EntryChange<Zone>> zones();

    /** Files that are not read, with the reason. */
    List<PlaceCatalog.Problem> zoneProblems();

    /** @throws IllegalArgumentException with the wrong field and the reason */
    Zone zone(String json);
}
