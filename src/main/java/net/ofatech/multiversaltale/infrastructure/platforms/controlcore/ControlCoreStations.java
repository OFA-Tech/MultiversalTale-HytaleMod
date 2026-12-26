package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.StationMenu;
import net.ofatech.multiversaltale.domain.ports.game.StationPage;

/** The Stations page in ControlCore's hub: everything /station does. */
final class ControlCoreStations {

    static final String ID = "multiversaltale:stations";

    private ControlCoreStations() {}

    static StationPage connect() {
        return of(ControlCoreApi.get().hub().pages());
    }

    static StationPage of(HubPagesApi pages) {
        return menu -> pages.register("multiversaltale", 1, page(menu))::close;
    }

    /** What one player has picked and typed, and the question they have not answered yet. */
    private static final class Pick {
        private String station = "";
        private String name = "";
        private String who = "";
        private String member = "";
        private String sure = "";
        private String follow;
        /** What was last asked about, so that nothing is confirmed before it was read. */
        private CompletableFuture<String> preview;
    }

    static HubPage page(StationMenu menu) {
        Map<net.ofatech.controlcore.domain.model.PlayerId, Pick> picks = new ConcurrentHashMap<>();
        return HubPage.of(
                        ID,
                        Text.of("Space stations"),
                        player -> content(
                                menu, PlayerId.of(player.value()), picks.computeIfAbsent(player, none -> new Pick())))
                .onClick(click -> clicked(menu, click, picks.computeIfAbsent(click.player(), none -> new Pick())));
    }

    private static Optional<Station> picked(StationMenu menu, PlayerId player, Pick pick) {
        List<Station> all = menu.stations(player);
        return all.stream()
                .filter(station -> station.id().equals(pick.station))
                .findFirst()
                .or(() -> all.stream().findFirst());
    }

    private static List<HubElement> content(StationMenu menu, PlayerId player, Pick pick) {
        List<HubElement> page = new ArrayList<>();
        Optional<Station> station = picked(menu, player, pick);
        page.add(HubElement.Paragraph.of("price", Text.of(menu.price(player))));
        page.add(HubElement.Field.of("name", key("name", "Name"), pick.name, 32));
        page.add(HubElement.Buttons.of("make", HubButton.of("create", key("create", "Build a station"))));
        if (station.isEmpty()) {
            return page;
        }
        Station shown = station.get();
        Map<String, Text> stations = new LinkedHashMap<>();
        menu.stations(player)
                .forEach(one -> stations.put(one.id(), Text.of(one.name() + " (" + menu.nameOf(one.owner()) + ")")));
        page.add(HubElement.Heading.of("yours", key("yours", "Your stations")));
        page.add(HubElement.Dropdown.of("station", key("station", "Station"), shown.id(), stations));
        menu.notice(player, shown).ifPresent(notice -> page.add(HubElement.Paragraph.of("hit", Text.of(notice))));
        page.add(HubElement.Buttons.of("travel", HubButton.of("go", key("go", "Travel there"))));
        Map<String, Text> members = new LinkedHashMap<>();
        members.put("", key("nobody", "Choose a player"));
        shown.members().forEach(member -> members.put(member.value().toString(), Text.of(menu.nameOf(member))));
        if (!menu.manages(player, shown)) {
            page.add(HubElement.Buttons.of("member-actions", HubButton.of("leave", key("leave", "Leave"))));
            return page;
        }
        Map<String, Text> online = new LinkedHashMap<>();
        online.put("", key("nobody", "Choose a player"));
        menu.others(player).forEach(other -> online.put(other.id().value().toString(), Text.of(other.name())));
        Map<String, Text> follows = new LinkedHashMap<>();
        menu.follows(player, shown.id()).forEach((body, words) -> follows.put(body, Text.of(words)));
        if (!follows.isEmpty()) {
            String chosen = pick.follow != null && follows.containsKey(pick.follow) ? pick.follow : shown.link();
            page.add(HubElement.Dropdown.of(
                    "follow", key("follow", "Follows"), follows.containsKey(chosen) ? chosen : "", follows));
            page.add(HubElement.Buttons.of("following", HubButton.of("refollow", key("refollow", "Follow this"))));
        }
        page.add(HubElement.Paragraph.of(
                "claim", key("claim", "Who may build follows this page. A change to the claim by hand is undone.")));
        page.add(HubElement.Buttons.of("naming", HubButton.of("rename", key("rename", "Rename to the name above"))));
        page.add(HubElement.Dropdown.of(
                "who", key("who", "Player"), online.containsKey(pick.who) ? pick.who : "", online));
        page.add(HubElement.Buttons.of("inviting", HubButton.of("invite", key("invite", "Invite"))));
        page.add(HubElement.Dropdown.of(
                "member", key("member", "Member"), members.containsKey(pick.member) ? pick.member : "", members));
        page.add(HubElement.Buttons.of(
                "owning",
                HubButton.of("remove", key("remove", "Remove member")),
                HubButton.of("handover", key("handover", "Make owner")),
                HubButton.of("close", key("close", "Close station"))));
        return page;
    }

    private static HubReply clicked(StationMenu menu, HubClick click, Pick pick) {
        PlayerId player = PlayerId.of(click.player().value());
        String value = click.value().orElse("");
        String sure = pick.sure;
        pick.sure = "";
        switch (click.elementId()) {
            case "name" -> pick.name = value;
            case "station" -> {
                pick.station = value;
                pick.member = "";
                pick.follow = null;
            }
            case "follow" -> pick.follow = value;
            case "who" -> pick.who = value;
            case "member" -> pick.member = value;
            case "create" -> {
                return said(menu.create(player, pick.name.strip()).getNow(""));
            }
            default -> {
                return picked(menu, player, pick)
                        .map(station -> act(menu, click.elementId(), player, station, pick, sure))
                        .orElseGet(HubReply::none);
            }
        }
        return HubReply.none();
    }

    private static HubReply act(
            StationMenu menu, String action, PlayerId player, Station station, Pick pick, String sure) {
        String id = station.id();
        if (action.equals("refollow")) {
            return refollow(menu, player, station, pick, sure);
        }
        String asked = action + " " + id + " " + pick.member;
        if ((action.equals("close") || action.equals("handover") && !pick.member.isEmpty()) && !asked.equals(sure)) {
            pick.sure = asked;
            return HubReply.of(
                    action.equals("close")
                            ? key("sure.close", "Press again to close it. The blocks stay, and nothing is paid back.")
                            : key("sure.handover", "Press again to make them the owner."));
        }
        return switch (action) {
            case "go" -> said(menu.go(player, id).getNow(""));
            case "rename" -> said(menu.rename(player, id, pick.name.strip()));
            case "invite" -> said(menu.invite(player, id, player(pick.who)));
            case "remove" -> said(menu.remove(player, id, player(pick.member)));
            case "handover" -> said(menu.handOver(player, id, player(pick.member)));
            case "leave" -> said(menu.remove(player, id, player));
            case "close" -> said(menu.close(player, id));
            default -> HubReply.none();
        };
    }

    /** The first press says what the choice brings, the second does it. */
    private static HubReply refollow(StationMenu menu, PlayerId player, Station station, Pick pick, String sure) {
        String body = pick.follow == null ? station.link() : pick.follow;
        String asked = "refollow " + station.id() + " " + body;
        if (!asked.equals(sure)) {
            pick.sure = asked;
            pick.preview = menu.preview(player, station.id(), body);
            String words = pick.preview.getNow("");
            return said(words.isEmpty() ? menu.working(player) : words + " " + menu.again(player));
        }
        if (!pick.preview.isDone()) {
            pick.sure = asked;
            return said(menu.working(player));
        }
        pick.follow = null;
        return said(menu.follow(player, station.id(), body));
    }

    private static PlayerId player(String picked) {
        return picked.isEmpty() ? null : PlayerId.of(UUID.fromString(picked));
    }

    private static HubReply said(String words) {
        return words.isEmpty() ? HubReply.none() : HubReply.of(Text.of(words));
    }

    private static Text key(String key, String english) {
        return Text.key("multiversaltale.menu.station." + key, english);
    }
}
