package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Locale;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.NotificationsApi;
import net.ofatech.controlcore.domain.model.hud.ToastLevel;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.space.EmergencyCall;
import net.ofatech.multiversaltale.domain.ports.game.CallDisplay;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.Translations;

/** A call shows as a toast, and stays in the chat so the position can be read again. */
public final class ControlCoreCallDisplay implements CallDisplay {

    private static final int SECONDS = 15;

    private final NotificationsApi notifications;
    private final Players players;
    private final Translations translations;

    public ControlCoreCallDisplay(NotificationsApi notifications, Players players, Translations translations) {
        this.notifications = notifications;
        this.players = players;
        this.translations = translations;
    }

    static CallDisplay connect(Players players, Translations translations) {
        return new ControlCoreCallDisplay(ControlCoreApi.get().notifications(), players, translations);
    }

    @Override
    public void received(PlayerId to, EmergencyCall call) {
        Spot at = call.at();
        String gas = call.gasPercent().isPresent()
                ? text(to, "suit.gas")
                        .replace("{n}", String.valueOf(call.gasPercent().getAsInt()))
                : text(to, "call.no_suit");
        // The name goes in last, so nothing in it is taken for a placeholder.
        String text = text(to, "call.received")
                .replace("{at}", block(at.x()) + " " + block(at.y()) + " " + block(at.z()))
                .replace("{speed}", String.format(Locale.ROOT, "%.1f", call.speed()))
                .replace("{gas}", gas)
                .replace("{place}", call.place().title(key -> translations.text(to, key)))
                .replace(
                        "{name}",
                        players.find(call.caller()).map(PlayerInfo::name).orElse("?"));
        notifications.message(id(to), text);
        notifications.toast(id(to), "", text, ToastLevel.ERROR, SECONDS);
    }

    @Override
    public void calledForYou(PlayerId caller) {
        notifications.toast(id(caller), "", text(caller, "call.for_you"), ToastLevel.INFO, SECONDS);
    }

    private String text(PlayerId player, String key) {
        return translations.text(player, "multiversaltale." + key);
    }

    private static long block(double position) {
        return (long) Math.floor(position);
    }

    private static net.ofatech.controlcore.domain.model.PlayerId id(PlayerId player) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
    }
}
