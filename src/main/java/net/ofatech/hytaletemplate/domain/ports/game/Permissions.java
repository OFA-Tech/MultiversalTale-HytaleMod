package net.ofatech.hytaletemplate.domain.ports.game;

import net.ofatech.hytaletemplate.domain.model.PlayerId;

public interface Permissions {

    boolean has(PlayerId player, String node);
}
