package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

public interface SpaceDisplay {

    void open(PlayerId player, SpaceScreen screen);
}
