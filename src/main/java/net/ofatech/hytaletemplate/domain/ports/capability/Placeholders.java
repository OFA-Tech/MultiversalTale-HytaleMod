package net.ofatech.hytaletemplate.domain.ports.capability;

import net.ofatech.hytaletemplate.domain.model.PlayerId;

/** Replaces placeholders such as {@code %player_name%} in text. Offered by a placeholder mod. */
public interface Placeholders {

    String resolve(PlayerId player, String text);
}
