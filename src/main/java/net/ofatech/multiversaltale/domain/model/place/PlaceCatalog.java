package net.ofatech.multiversaltale.domain.model.place;

import java.util.List;

/** The places that loaded, and what was wrong with the files that did not. */
public record PlaceCatalog(List<PlaceSheet> places, List<Problem> problems) {

    public record Problem(String file, String reason) {}
}
