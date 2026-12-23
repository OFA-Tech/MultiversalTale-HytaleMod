package net.ofatech.hytaletemplate.domain.model;

import java.time.Instant;
import net.ofatech.hytaletemplate.domain.guard.Guard;

/** One player greeting another. */
public record Greeting(PlayerInfo sender, PlayerInfo target, String text, Instant sentAt) {

    public Greeting {
        Guard.notNull(sender, "sender");
        Guard.notNull(target, "target");
        Guard.notBlank(text, "text");
        Guard.notNull(sentAt, "sentAt");
    }

    public Greeting withText(String newText) {
        return new Greeting(sender, target, newText, sentAt);
    }
}
