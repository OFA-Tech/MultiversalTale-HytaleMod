package net.ofatech.multiversaltale.domain.model.place;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;

/**
 * The places that loaded, and what was wrong with the files that did not.
 *
 * @param sky every sun, planet and moon, also those nobody can go to
 * @param otherUniverses ids of other universes and of everything inside one
 */
public record PlaceCatalog(
        List<PlaceSheet> places,
        List<SkyBody> sky,
        List<Problem> problems,
        Optional<PlaceSheet> main,
        List<Realm> realms,
        Set<String> otherUniverses) {

    public PlaceCatalog(
            List<PlaceSheet> places,
            List<SkyBody> sky,
            List<Problem> problems,
            Optional<PlaceSheet> main,
            List<Realm> realms) {
        this(places, sky, problems, main, realms, Set.of());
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
