package net.ofatech.hytaletemplate.domain.model;

import net.ofatech.hytaletemplate.domain.guard.Guard;

/**
 * User-editable mod settings.
 *
 * @param welcomeEnabled whether players get a welcome message when they join
 * @param welcomeMessage welcome text, {@code {player}} is replaced by the player name
 * @param greetingFormat greeting text, {@code {sender}} and {@code {target}} are replaced
 */
public record ModSettings(boolean welcomeEnabled, String welcomeMessage, String greetingFormat) {

    public static final ModSettings DEFAULTS =
            new ModSettings(true, "Welcome to the server, {player}!", "{sender} says hello to you, {target}!");

    public ModSettings {
        Guard.notNull(welcomeMessage, "welcomeMessage");
        Guard.notNull(greetingFormat, "greetingFormat");
    }
}
