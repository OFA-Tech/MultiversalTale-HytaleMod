package net.ofatech.multiversaltale.domain.model.place;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;

/**
 * The places that loaded, and what was wrong with the files that did not.
 *
 * @param sky every sun, planet and moon, also those nobody can go to
 * @param universeOf every other universe and whatever is inside one, each with its universe's id
 * @param sourceOf every counterpart with the id of the place it repeats
 */
public record PlaceCatalog(
        List<PlaceSheet> places,
        List<SkyBody> sky,
        List<Problem> problems,
        Optional<PlaceSheet> main,
        List<Realm> realms,
        Map<String, String> universeOf,
        Map<String, String> sourceOf) {

    public PlaceCatalog(
            List<PlaceSheet> places,
            List<SkyBody> sky,
            List<Problem> problems,
            Optional<PlaceSheet> main,
            List<Realm> realms) {
        this(places, sky, problems, main, realms, Map.of(), Map.of());
    }

    public PlaceCatalog(List<PlaceSheet> places, List<SkyBody> sky, List<Problem> problems, Optional<PlaceSheet> main) {
        this(places, sky, problems, main, List.of());
    }

    public PlaceCatalog(List<PlaceSheet> places, List<SkyBody> sky, List<Problem> problems) {
        this(places, sky, problems, Optional.empty());
    }

    public PlaceCatalog(List<PlaceSheet> places, List<Problem> problems) {
        this(places, List.of(), problems);
    }

    /** @param place the id of the place this switched off; empty where nothing is off or the id cannot be read */
    public record Problem(String file, String reason, Optional<String> place) {

        public Problem(String file, String reason) {
            this(file, reason, Optional.empty());
        }
    }
}
