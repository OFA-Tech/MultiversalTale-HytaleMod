package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.NotificationsApi;
import net.ofatech.controlcore.domain.model.hud.ToastLevel;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus.Note;
import net.ofatech.multiversaltale.domain.ports.game.SuitDisplay;
import net.ofatech.multiversaltale.domain.ports.game.Translations;

/** One line in ControlCore's warning bar. */
public final class ControlCoreSuitDisplay implements SuitDisplay {

    private static final String BAR = "multiversaltale:suit";

    private final NotificationsApi notifications;
    private final Translations translations;

    public ControlCoreSuitDisplay(NotificationsApi notifications, Translations translations) {
        this.notifications = notifications;
        this.translations = translations;
    }

    static SuitDisplay connect(Translations translations) {
        return new ControlCoreSuitDisplay(ControlCoreApi.get().notifications(), translations);
    }

    @Override
    public void show(PlayerId player, SuitStatus status) {
        List<String> parts = new ArrayList<>();
        if (status.note() != Note.NONE) {
            String note = text(player, "note." + status.note());
            parts.add(status.inTheWay()
                    .map(body -> note.replace("{n}", translations.text(player, body)))
                    .orElse(note));
        }
        parts.add(text(player, "gas").replace("{n}", String.valueOf(status.gasPercent())));
        status.speed().ifPresent(speed -> parts.add(text(player, "speed").replace("{n}", String.valueOf(speed))));
        status.distance()
                .ifPresent(blocks -> parts.add(text(player, "distance").replace("{n}", String.valueOf(blocks))));
        notifications.warning(id(player), BAR, String.join(" | ", parts), level(status.note()), 0);
    }

    @Override
    public void refuse(PlayerId player, Refusal why) {
        notifications.toast(id(player), "", text(player, "refused." + why), ToastLevel.WARNING, 3);
    }

    @Override
    public void hide(PlayerId player) {
        notifications.clearWarning(id(player), BAR);
    }

    private String text(PlayerId player, String key) {
        return translations.text(player, "multiversaltale.suit." + key.toLowerCase(Locale.ROOT));
    }

    private static ToastLevel level(Note note) {
        return switch (note) {
            case NONE -> ToastLevel.INFO;
            case LOW, ASKS_AGAIN, IN_THE_WAY -> ToastLevel.WARNING;
            case VERY_LOW, CANNOT_RETURN -> ToastLevel.ERROR;
        };
    }

    private static net.ofatech.controlcore.domain.model.PlayerId id(PlayerId player) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
    }
}
