package net.ofatech.hytaletemplate.domain.ports.game;

import net.ofatech.hytaletemplate.domain.model.PlayerId;

public interface Messenger {

    void send(PlayerId player, String text);

    void broadcast(String text);
}
