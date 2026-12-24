package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

public interface Permissions {

    boolean has(PlayerId player, String node);
}
