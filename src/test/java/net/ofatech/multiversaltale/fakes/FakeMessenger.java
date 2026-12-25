package net.ofatech.multiversaltale.fakes;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;

public final class FakeMessenger implements Messenger {

    public record Sent(PlayerId to, String text) {}

    public final List<Sent> sent = new CopyOnWriteArrayList<>();
    public final List<String> broadcasts = new CopyOnWriteArrayList<>();

    public boolean broken;

    @Override
    public void send(PlayerId player, String text) {
        if (broken) {
            throw new IllegalStateException("no chat");
        }
        sent.add(new Sent(player, text));
    }

    @Override
    public void broadcast(String text) {
        broadcasts.add(text);
    }

    public List<String> textsTo(PlayerId player) {
        return sent.stream().filter(s -> s.to().equals(player)).map(Sent::text).toList();
    }
}
