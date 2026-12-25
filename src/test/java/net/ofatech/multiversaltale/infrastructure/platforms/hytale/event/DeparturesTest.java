package net.ofatech.multiversaltale.infrastructure.platforms.hytale.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import org.junit.jupiter.api.Test;

class DeparturesTest {

    private final List<DomainEvent> published = new ArrayList<>();
    private final Map<UUID, Object> online = new HashMap<>();
    private final Departures<Object> departures = new Departures<>(online::get, new EventPublisher() {
        @Override
        public <E extends DomainEvent> E publish(E event) {
            published.add(event);
            return event;
        }
    });
    private final UUID uuid = UUID.randomUUID();
    private final PlayerInfo player = new PlayerInfo(new PlayerId(uuid), "Ana");

    @Test
    void leavingIsPublishedWhileTheServerStillHoldsThatConnection() {
        Object first = new Object();
        online.put(uuid, first);

        departures.left(uuid, first, player);

        assertThat(published).containsExactly(new PlayerLeft(player));
    }

    @Test
    void aLateSecondRemovalDoesNotEndTheNewConnection() {
        Object first = new Object();
        online.put(uuid, first);
        departures.left(uuid, first, player);
        online.put(uuid, new Object());
        published.clear();

        departures.left(uuid, first, player);

        assertThat(published).isEmpty();
    }

    @Test
    void aSecondRemovalOfAPlayerWhoIsGoneIsNotPublished() {
        Object first = new Object();

        departures.left(uuid, first, player);

        assertThat(published).isEmpty();
    }
}
