package net.ofatech.multiversaltale.domain.model;

import java.util.UUID;
import net.ofatech.multiversaltale.domain.guard.Guard;

/** Stable identity of a player. */
public record PlayerId(UUID value) {

    public PlayerId {
        Guard.notNull(value, "value");
    }

    public static PlayerId of(UUID value) {
        return new PlayerId(value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
