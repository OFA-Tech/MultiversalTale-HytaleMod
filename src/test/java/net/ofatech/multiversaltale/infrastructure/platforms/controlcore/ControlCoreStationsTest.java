package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.ofatech.controlcore.domain.model.hub.HubClick;
import net.ofatech.controlcore.domain.model.hub.HubElement;
import net.ofatech.controlcore.domain.model.hub.HubPage;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.StationMenu;
import org.junit.jupiter.api.Test;

class ControlCoreStationsTest {

    private final PlayerId ana = PlayerId.of(UUID.randomUUID());
    private final PlayerInfo ben = new PlayerInfo(PlayerId.of(UUID.randomUUID()), "Ben");
    private final Station station =
            new Station("one", 0, "Home", ana, Set.of(ben.id()), Station.State.OPEN, "claim", "multiversaltale:moon");
    private final List<String> done = new ArrayList<>();
    private boolean manages = true;
    private String cost = "price";
    private final CompletableFuture<String> slow = new CompletableFuture<>();

    private final HubPage page = ControlCoreStations.page(new StationMenu() {
        @Override
        public List<Station> stations(PlayerId viewer) {
            return List.of(station);
        }

        @Override
        public boolean manages(PlayerId viewer, Station shown) {
            return manages;
        }

        @Override
        public Optional<String> notice(PlayerId viewer, Station shown) {
            return Optional.empty();
        }

        @Override
        public String nameOf(PlayerId player) {
            return "Ben";
        }

        @Override
        public List<PlayerInfo> others(PlayerId viewer) {
            return List.of(ben);
        }

        @Override
        public String price(PlayerId viewer) {
            return cost;
        }

        @Override
        public CompletableFuture<String> create(PlayerId player, String name) {
            return say("create " + name);
        }

        @Override
        public CompletableFuture<String> go(PlayerId player, String id) {
            return say("go " + id);
        }

        @Override
        public String rename(PlayerId player, String id, String name) {
            return say("rename " + name).join();
        }

        @Override
        public String invite(PlayerId player, String id, PlayerId other) {
            return say("invite " + ben.id().equals(other)).join();
        }

        @Override
        public String remove(PlayerId player, String id, PlayerId member) {
            return say("remove " + (ana.equals(member) ? "self" : "member")).join();
        }

        @Override
        public String handOver(PlayerId player, String id, PlayerId member) {
            return say("handover " + ben.id().equals(member)).join();
        }

        @Override
        public String close(PlayerId player, String id) {
            return say("close " + id).join();
        }

        @Override
        public Map<String, String> follows(PlayerId viewer, String id) {
            return Map.of("", "nothing", "multiversaltale:mars", "Mars");
        }

        @Override
        public CompletableFuture<String> preview(PlayerId player, String id, String body) {
            return slow;
        }

        @Override
        public String follow(PlayerId player, String id, String body) {
            return say("follow " + body).join();
        }

        @Override
        public String working(PlayerId player) {
            return "working";
        }

        @Override
        public String again(PlayerId player) {
            return "again";
        }

        private CompletableFuture<String> say(String what) {
            done.add(what);
            return CompletableFuture.completedFuture("ok");
        }
    });

    private void press(String element, String value) {
        page.onClick()
                .apply(new HubClick(
                        new net.ofatech.controlcore.domain.model.PlayerId(ana.value()),
                        ControlCoreStations.ID,
                        element,
                        Optional.ofNullable(value)));
    }

    @Test
    void everyControlDoesItsWork() {
        press("name", " Base ");
        press("create", null);
        press("go", null);
        press("rename", null);
        press("who", ben.id().value().toString());
        press("invite", null);
        press("member", ben.id().value().toString());
        press("remove", null);
        press("leave", null);

        assertThat(done)
                .containsExactly("create Base", "go one", "rename Base", "invite true", "remove member", "remove self");
    }

    @Test
    void closingAndHandingOverNeedASecondPress() {
        press("member", ben.id().value().toString());
        press("handover", null);
        press("close", null);
        press("go", null);
        press("close", null);
        assertThat(done).containsExactly("go one");

        press("close", null);
        press("handover", null);
        press("handover", null);
        assertThat(done).containsExactly("go one", "close one", "handover true");
    }

    @Test
    void followingNeedsASecondPressAfterThePreviewWasThere() {
        press("follow", "multiversaltale:mars");
        press("refollow", null);
        press("refollow", null);
        assertThat(done).isEmpty();

        slow.complete("cold");
        press("refollow", null);
        assertThat(done).containsExactly("follow multiversaltale:mars");
    }

    @Test
    void thePageShowsWhatABuildCostsThisPlayer() {
        cost = "A station costs 40 iron bars and 7 copper bars.";

        assertThat(page.content().apply(new net.ofatech.controlcore.domain.model.PlayerId(ana.value())))
                .filteredOn(element -> element.id().equals("price"))
                .singleElement()
                .asString()
                .contains("A station costs 40 iron bars and 7 copper bars.");
    }

    @Test
    void aMemberSeesOnlyTravelAndLeaving() {
        manages = false;

        assertThat(page.content().apply(new net.ofatech.controlcore.domain.model.PlayerId(ana.value())))
                .extracting(HubElement::id)
                .contains("travel", "member-actions")
                .doesNotContain("owning", "naming", "inviting", "follow", "following");
    }
}
