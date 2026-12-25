package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.HubPagesApi;
import net.ofatech.controlcore.domain.model.hub.HubButton;
import net.ofatech.controlcore.domain.model.hub.HubClick;
import net.ofatech.controlcore.domain.model.hub.HubElement;
import net.ofatech.controlcore.domain.model.hub.HubPage;
import net.ofatech.controlcore.domain.model.hub.HubReply;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.ports.game.Menu;
import net.ofatech.multiversaltale.domain.ports.game.MenuPage;

/** Our page in ControlCore's hub: players reach it with the key that opens ControlCore. */
final class ControlCoreMenu {

    static final String ID = "multiversaltale:menu";

    private ControlCoreMenu() {}

    static MenuPage connect() {
        return of(ControlCoreApi.get().hub().pages());
    }

    static MenuPage of(HubPagesApi pages) {
        return menu -> pages.register("multiversaltale", 0, page(menu))::close;
    }

    static HubPage page(Menu menu) {
        // Who each player last picked in the list.
        Map<net.ofatech.controlcore.domain.model.PlayerId, String> picked = new ConcurrentHashMap<>();
        return HubPage.of(ID, Text.of("MultiversalTale"), player -> content(menu, player.value(), picked.get(player)))
                .onClick(click -> clicked(menu, click, picked));
    }

    private static List<HubElement> content(Menu menu, UUID player, String picked) {
        Map<String, Text> who = new LinkedHashMap<>();
        who.put("", key("who.none", "Choose a player"));
        for (PlayerInfo other : menu.others(PlayerId.of(player))) {
            who.put(other.id().value().toString(), Text.of(other.name()));
        }
        return List.of(
                HubElement.Buttons.of(
                        "screens",
                        HubButton.of("places", key("places", "Places")),
                        HubButton.of("space", key("space", "Space")),
                        HubButton.of("stations", key("stations", "Space stations")),
                        HubButton.of("revive", key("revive", "Come back to life"))),
                HubElement.Heading.of("help", key("help", "Help someone floating near you")),
                HubElement.Dropdown.of(
                        "who", key("who", "Player"), picked != null && who.containsKey(picked) ? picked : "", who),
                HubElement.Buttons.of(
                        "rescue",
                        HubButton.of("air", key("air", "Give air")),
                        HubButton.of("pull", key("pull", "Pull")),
                        HubButton.of("stop", key("stop", "Stop pulling"))));
    }

    private static HubReply clicked(
            Menu menu, HubClick click, Map<net.ofatech.controlcore.domain.model.PlayerId, String> picked) {
        PlayerId player = PlayerId.of(click.player().value());
        String chosen = picked.getOrDefault(click.player(), "");
        PlayerId other = chosen.isEmpty() ? null : PlayerId.of(UUID.fromString(chosen));
        switch (click.elementId()) {
            case "who" -> picked.put(click.player(), click.value().orElse(""));
            case "places" -> menu.openPlaces(player);
            case "space" -> menu.openSpace(player);
            case "stations" -> {
                return HubReply.none().opening(ControlCoreStations.ID);
            }
            case "revive" -> {
                return HubReply.of(Text.of(menu.comeBack(player)));
            }
            case "air" -> {
                return HubReply.of(Text.of(menu.help(player, other, false)));
            }
            case "pull" -> {
                return HubReply.of(Text.of(menu.help(player, other, true)));
            }
            case "stop" -> {
                return HubReply.of(Text.of(menu.stopHelping(player)));
            }
            default -> {}
        }
        return HubReply.none();
    }

    private static Text key(String key, String english) {
        return Text.key("multiversaltale.menu." + key, english);
    }
}
