package net.ofatech.multiversaltale.domain.ports.place;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;

/** The admins' own files for the sky, in the order of their names. Files that cannot be read are reported and left out. */
public interface SkyFiles {

    List<EntryChange<SkyEvent>> events();

    List<EntryChange<SeasonSet>> seasons();

    /** @throws IllegalArgumentException if the text is not a whole event */
    SkyEvent event(String json);

    /** Files that are not read, with the reason. */
    List<PlaceCatalog.Problem> problems();
}
