package net.ofatech.multiversaltale.domain.event;

import java.time.LocalDateTime;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;

/**
 * @param since when this run began, in the world's time. It is the same when the event is announced again after a restart or
 *     after something covered it, so a mod that rewards once keeps it
 */
public record SkyEventStarted(String world, SkyEvent event, boolean byHand, LocalDateTime since)
        implements DomainEvent {}
