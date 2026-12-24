package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.NotificationsApi;
import net.ofatech.controlcore.domain.model.hud.ToastLevel;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Stage;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;

/** Shows each danger as a warning bar that stays until the danger is over. */
public final class ControlCoreWarnings implements DangerWarnings {

    private final NotificationsApi notifications;

    public ControlCoreWarnings(NotificationsApi notifications) {
        this.notifications = notifications;
    }

    static DangerWarnings connect() {
        return new ControlCoreWarnings(ControlCoreApi.get().notifications());
    }

    @Override
    public void show(PlayerId player, Danger danger, Stage stage) {
        var id = net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
        String warning = "multiversaltale:" + danger;
        if (stage == Stage.NONE) {
            notifications.clearWarning(id, warning);
        } else {
            ToastLevel level = stage == Stage.HARM ? ToastLevel.ERROR : ToastLevel.WARNING;
            notifications.warning(id, warning, text(danger, stage), level, 0);
        }
    }

    private static String text(Danger danger, Stage stage) {
        return switch (danger) {
            case PRESSURE -> stage == Stage.HARM ? "You are passing out" : "No pressure! Get inside or put on a suit";
            case AIR -> "No air here";
            case COLD ->
                pick(stage, "You are freezing. Find sunlight or shelter", "Frostbite soon", "The cold is hurting you");
            case HEAT -> pick(stage, "Direct sunlight. Find shade", "Burns soon", "The sun is burning you");
            case RADIATION -> pick(stage, "Radiation here", "Radiation sickness soon", "You have radiation sickness");
        };
    }

    private static String pick(Stage stage, String firstSign, String soon, String harm) {
        return switch (stage) {
            case HARM -> harm;
            case SOON -> soon;
            default -> firstSign;
        };
    }
}
