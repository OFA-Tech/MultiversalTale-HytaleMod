package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Locale;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.NotificationsApi;
import net.ofatech.controlcore.domain.model.hud.ToastLevel;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Stage;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;
import net.ofatech.multiversaltale.domain.ports.game.Translations;

/** Shows each danger as a warning bar that stays until the danger is over. */
public final class ControlCoreWarnings implements DangerWarnings {

    private final NotificationsApi notifications;
    private final Translations translations;

    public ControlCoreWarnings(NotificationsApi notifications, Translations translations) {
        this.notifications = notifications;
        this.translations = translations;
    }

    static DangerWarnings connect(Translations translations) {
        return new ControlCoreWarnings(ControlCoreApi.get().notifications(), translations);
    }

    @Override
    public void show(PlayerId player, Danger danger, Stage stage) {
        var id = net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
        String warning = "multiversaltale:" + danger;
        if (stage == Stage.NONE) {
            notifications.clearWarning(id, warning);
        } else {
            String key = ("multiversaltale.warnings." + danger + "." + stage).toLowerCase(Locale.ROOT);
            ToastLevel level = stage == Stage.HARM ? ToastLevel.ERROR : ToastLevel.WARNING;
            notifications.warning(id, warning, translations.text(player, key), level, 0);
        }
    }
}
