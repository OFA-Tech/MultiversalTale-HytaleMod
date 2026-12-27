package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import net.ofatech.multiversaltale.application.ghost.GhostModule;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.fakes.FakePlayers;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

class MenuModuleTest {

    private final FakePlayers players = new FakePlayers();
    private final PlayerInfo ana = players.join("Ana");
    private final MenuModule menu = new MenuModule(
            null,
            null,
            null,
            players,
            (player, key) -> Lang.read("en-US").get(key),
            new GhostModule(null, null, null, null));

    @Test
    void theListHasEveryoneElseByName() {
        PlayerInfo carl = players.join("carl");
        PlayerInfo ben = players.join("Ben");

        assertThat(menu.others(ana.id())).containsExactly(ben, carl);
    }

    @Test
    void helpNeedsSomeoneWhoIsOnline() {
        String unknown = Lang.read("en-US").get("multiversaltale.space.help.unknown");

        assertThat(menu.help(ana.id(), null, false)).isEqualTo(unknown);
        assertThat(menu.help(ana.id(), PlayerId.of(UUID.randomUUID()), true)).isEqualTo(unknown);
    }
}
