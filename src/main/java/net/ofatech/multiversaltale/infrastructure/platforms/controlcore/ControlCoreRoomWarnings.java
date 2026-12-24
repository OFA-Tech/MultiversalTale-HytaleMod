package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.NotificationsApi;
import net.ofatech.controlcore.domain.model.hud.ToastLevel;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.domain.ports.game.RoomWarnings;
import net.ofatech.multiversaltale.domain.ports.game.Translations;

/** Shows how long the air of a room lasts as a warning bar, until it is safe or over. */
public final class ControlCoreRoomWarnings implements RoomWarnings {

    private static final String WARNING = "multiversaltale:ROOM";

    private final NotificationsApi notifications;
    private final Translations translations;

    public ControlCoreRoomWarnings(NotificationsApi notifications, Translations translations) {
        this.notifications = notifications;
        this.translations = translations;
    }

    static RoomWarnings connect(Translations translations) {
        return new ControlCoreRoomWarnings(ControlCoreApi.get().notifications(), translations);
    }

    @Override
    public void show(PlayerId player, RoomEnd end) {
        String text = translations
                .text(player, "multiversaltale.warnings.room." + (end.open() ? "open" : "off"))
                .replace("{n}", String.valueOf(end.secondsLeft()));
        notifications.warning(id(player), WARNING, text, ToastLevel.ERROR, 0);
    }

    @Override
    public void hide(PlayerId player) {
        notifications.clearWarning(id(player), WARNING);
    }

    private static net.ofatech.controlcore.domain.model.PlayerId id(PlayerId player) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
    }
}
