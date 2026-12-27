package net.ofatech.multiversaltale.fakes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.PlayerTime;

/** Records show and clear calls so a test can check when the fixed sky is sent. */
public final class FakePlayerTime implements PlayerTime {

    public final List<Shown> shown = new ArrayList<>();
    public final List<PlayerId> cleared = new ArrayList<>();
    /** The last world each player was shown noon in, so a test can tell a resend from a repeat. */
    public final Map<PlayerId, String> shownWorld = new HashMap<>();

    @Override
    public void show(PlayerId player, double dayProgress) {
        shown.add(new Shown(player, dayProgress));
        shownWorld.put(player, String.valueOf(dayProgress));
    }

    @Override
    public void clear(PlayerId player) {
        cleared.add(player);
        shownWorld.remove(player);
    }

    public record Shown(PlayerId player, double dayProgress) {}
}
