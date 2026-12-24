package net.ofatech.multiversaltale.domain.model.place;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;

/**
 * The places that loaded, and what was wrong with the files that did not.
 *
 * @param sky every sun, planet and moon, also those nobody can go to
 */
public record PlaceCatalog(List<PlaceSheet> places, List<SkyBody> sky, List<Problem> problems) {

    public PlaceCatalog(List<PlaceSheet> places, List<Problem> problems) {
        this(places, List.of(), problems);
    }

    public record Problem(String file, String reason) {}
}
