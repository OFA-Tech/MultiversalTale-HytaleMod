package net.ofatech.multiversaltale.domain.model.place;

import java.util.List;
import java.util.Optional;

/**
 * What the Places page shows to one player, in their language. Says nothing about how it is drawn.
 *
 * @param details the chosen place; empty if this server has no places
 * @param sky what the sky of the player's world shows and what comes; empty where it has no events
 * @param stations the player's open stations, with a heading only when there are names
 * @param note answer to the last click, or empty text
 * @param survivorReturn the way back for players who survive in space; empty anywhere else
 * @param canGiveUp whether to offer the control that is held to give up
 * @param done the player travelled, so the page should close
 */
public record PlacesView(
        List<Row> places,
        Optional<Details> details,
        List<String> sky,
        Optional<StationList> stations,
        List<Button> buttons,
        String note,
        String credit,
        Optional<Button> survivorReturn,
        boolean canGiveUp,
        boolean done) {

    /**
     * @param status why the place is special right now, or empty text
     * @param depth how many bodies it goes around, limited so that the text stays on the page
     */
    public record Row(String id, String label, String status, boolean chosen, int depth) {}

    public record Details(String title, List<String> facts, String dangers) {}

    public record StationList(String heading, List<String> names) {}

    /** @param action what to give back when it is clicked */
    public record Button(String action, String label, boolean enabled) {}
}
