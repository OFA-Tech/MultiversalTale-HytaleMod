package net.ofatech.multiversaltale.domain.ports.game;

import net.ofatech.multiversaltale.domain.model.PlayerId;

public interface Messenger {

    void send(PlayerId player, String text);

    void broadcast(String text);
}
