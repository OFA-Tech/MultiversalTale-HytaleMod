package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.domain.model.hub.HubClick;
import net.ofatech.controlcore.domain.model.hub.HubElement;
import net.ofatech.controlcore.domain.model.hub.HubPage;
import net.ofatech.controlcore.domain.model.hub.HubReply;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.ports.game.Menu;
import org.junit.jupiter.api.Test;

class ControlCoreMenuTest {

    private final PlayerId ana = PlayerId.of(UUID.randomUUID());
    private final PlayerInfo ben = new PlayerInfo(PlayerId.of(UUID.randomUUID()), "Ben");
    private final List<String> done = new ArrayList<>();
    private List<PlayerInfo> online = List.of(ben);

    private final HubPage page = ControlCoreMenu.page(new Menu() {
        @Override
        public List<PlayerInfo> others(PlayerId player) {
            return online;
        }

        @Override
        public void openPlaces(PlayerId player) {
            done.add("places");
        }

        @Override
        public void openSpace(PlayerId player) {
            done.add("space");
        }

        @Override
        public String help(PlayerId player, PlayerId other, boolean pull) {
            done.add((pull ? "pull " : "air ") + (ben.id().equals(other) ? "Ben" : other));
            return "answer";
        }

        @Override
        public String stopHelping(PlayerId player) {
            done.add("stop");
            return "stopped";
        }

        @Override
        public String comeBack(PlayerId player) {
            done.add("revive");
            return "alive";
        }
    });

    private HubReply press(String element, String value) {
        return page.onClick()
                .apply(new HubClick(
                        new net.ofatech.controlcore.domain.model.PlayerId(ana.value()),
                        ControlCoreMenu.ID,
                        element,
                        Optional.ofNullable(value)));
    }

    private HubElement.Dropdown list() {
        return page.content().apply(new net.ofatech.controlcore.domain.model.PlayerId(ana.value())).stream()
                .filter(HubElement.Dropdown.class::isInstance)
                .map(HubElement.Dropdown.class::cast)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void theButtonsOpenTheScreensAndHelpWhoeverIsPicked() {
        press("places", null);
        press("space", null);
        press("air", null);
        press("who", ben.id().value().toString());
        HubReply pulled = press("pull", null);
        press("air", null);
        press("stop", null);
        press("revive", null);

        assertThat(done).containsExactly("places", "space", "air null", "pull Ben", "air Ben", "stop", "revive");
        assertThat(pulled).isEqualTo(HubReply.of(Text.of("answer")));
        assertThat(list().value()).isEqualTo(ben.id().value().toString());
    }

    @Test
    void someoneWhoLeftIsNoLongerShownAsPicked() {
        press("who", ben.id().value().toString());
        online = List.of();

        assertThat(list().value()).isEmpty();
    }
}
