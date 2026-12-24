package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

@FunctionalInterface
public interface Combat {

    boolean fighting(PlayerId player);
}
