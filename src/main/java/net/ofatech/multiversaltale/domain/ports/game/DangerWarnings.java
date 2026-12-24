package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Stage;

@FunctionalInterface
public interface DangerWarnings {

    /** Replaces the player's warning for this danger; {@link Stage#NONE} takes it away. */
    void show(PlayerId player, Danger danger, Stage stage);
}
