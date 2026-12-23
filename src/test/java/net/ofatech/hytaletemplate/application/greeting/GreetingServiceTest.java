package net.ofatech.hytaletemplate.application.greeting;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.ofatech.hytaletemplate.application.event.DomainEventBus;
import net.ofatech.hytaletemplate.domain.event.GreetingSending;
import net.ofatech.hytaletemplate.domain.event.GreetingSent;
import net.ofatech.hytaletemplate.domain.model.ModSettings;
import net.ofatech.hytaletemplate.domain.model.PlayerInfo;
import net.ofatech.hytaletemplate.domain.ports.capability.Placeholders;
import net.ofatech.hytaletemplate.domain.ports.platform.Capabilities;
import net.ofatech.hytaletemplate.fakes.FakeClock;
import net.ofatech.hytaletemplate.fakes.FakeMessenger;
import net.ofatech.hytaletemplate.fakes.FakePlayerData;
import net.ofatech.hytaletemplate.fakes.FakePlayers;
import net.ofatech.hytaletemplate.fakes.FakeSettings;
import net.ofatech.hytaletemplate.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class GreetingServiceTest {

    private final FakePlayers players = new FakePlayers();
    private final FakeMessenger messenger = new FakeMessenger();
    private final FakePlayerData playerData = new FakePlayerData();
    private final FakeSettings settings = new FakeSettings();
    private final FakeClock clock = new FakeClock();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private Capabilities capabilities = new NoCapabilities();

    private final PlayerInfo alice = players.join("Alice");
    private final PlayerInfo bob = players.join("Bob");

    private GreetingService service() {
        return new GreetingService(players, messenger, playerData, settings, capabilities, events, clock);
    }

    @Test
    void greetsAnOnlinePlayerAndRemembersIt() {
        List<GreetingSent> sent = new ArrayList<>();
        events.subscribe(GreetingSent.class, sent::add);

        var result = service().greet(alice, " bob ");

        assertThat(result.isSuccess()).isTrue();
        assertThat(messenger.textsTo(bob.id())).containsExactly("Alice says hello to you, Bob!");
        assertThat(service().hasBeenGreeted(bob.id())).isTrue();
        assertThat(service().lastGreetedAt(bob.id())).contains(clock.now);
        assertThat(sent).hasSize(1);
    }

    @Test
    void rejectsUnknownSelfAndEmptyTargets() {
        assertThat(service().greet(alice, "Nobody").error().code()).isEqualTo("Greeting.PlayerNotFound");
        assertThat(service().greet(alice, "alice").error().code()).isEqualTo("Greeting.Self");
        assertThat(service().greet(alice, "  ").error().code()).isEqualTo("Greeting.EmptyTarget");
        assertThat(messenger.sent).isEmpty();
    }

    @Test
    void listenersCanRewriteOrCancel() {
        events.subscribe(GreetingSending.class, e -> e.setText("Rewritten"));
        assertThat(service().greet(alice, "Bob").value().text()).isEqualTo("Rewritten");

        events.subscribe(GreetingSending.class, GreetingSending::cancel);
        assertThat(service().greet(alice, "Bob").error().code()).isEqualTo("Greeting.Cancelled");
        assertThat(messenger.textsTo(bob.id())).containsExactly("Rewritten");
    }

    @Test
    void welcomeFollowsSettingsAndPlaceholders() {
        capabilities = new WithPlaceholders((player, text) -> text.replace("%time%", "noon"));
        settings.settings = new ModSettings(true, "Hi {player}, it is %time%", "x");
        service().welcome(alice);

        settings.settings = new ModSettings(false, "ignored", "x");
        service().welcome(bob);

        assertThat(messenger.textsTo(alice.id())).containsExactly("Hi Alice, it is noon");
        assertThat(messenger.textsTo(bob.id())).isEmpty();
    }

    private static final class NoCapabilities implements Capabilities {
        @Override
        public <T> Optional<T> find(Class<T> capability) {
            return Optional.empty();
        }
    }

    private record WithPlaceholders(Placeholders placeholders) implements Capabilities {
        @Override
        public <T> Optional<T> find(Class<T> capability) {
            return capability == Placeholders.class ? Optional.of(capability.cast(placeholders)) : Optional.empty();
        }
    }
}
