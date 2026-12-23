package net.ofatech.hytaletemplate.application.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import net.ofatech.hytaletemplate.api.GreetingApi;
import net.ofatech.hytaletemplate.api.TemplateApi;
import net.ofatech.hytaletemplate.domain.event.GreetingSending;
import net.ofatech.hytaletemplate.domain.event.PlayerJoined;
import net.ofatech.hytaletemplate.domain.model.ModSettings;
import net.ofatech.hytaletemplate.domain.model.PlayerInfo;
import net.ofatech.hytaletemplate.domain.result.ErrorType;
import net.ofatech.hytaletemplate.fakes.FakePlatform;
import net.ofatech.hytaletemplate.fakes.TestModPlatforms;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Builds every discovered component against fake ports: the "does it all resolve" test. */
class ModRuntimeTest {

    private final FakePlatform platform = new FakePlatform();
    private final ModRuntime runtime = new ModRuntime(platform, ModRuntimeTest.class.getClassLoader());

    @AfterEach
    void shutDown() {
        runtime.shutdown();
    }

    @Test
    void setupResolvesAndRegistersEveryComponent() {
        runtime.setup();

        assertThat(platform.commands.commands).containsKey("greet");
        assertThat(platform.connectedPublisher).isNotNull();
        assertThat(platform.log.contains("Set up on Fake")).isTrue();
    }

    @Test
    void gameEventsReachDiscoveredHandlers() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");

        platform.connectedPublisher.publish(new PlayerJoined(alice));

        assertThat(platform.messenger.textsTo(alice.id())).containsExactly("Welcome to the server, Alice!");
    }

    @Test
    void commandsRunThroughTheirSpec() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");
        PlayerInfo bob = platform.players.join("Bob");

        var ok = platform.commands.run("greet", alice, Map.of("player", "bob"));
        var missing = platform.commands.run("greet", alice, Map.of("player", "Nobody"));

        assertThat(ok.value().text()).contains("You greeted Bob.");
        assertThat(platform.messenger.textsTo(bob.id())).containsExactly("Alice says hello to you, Bob!");
        assertThat(missing.error().type()).isEqualTo(ErrorType.NOT_FOUND);
        assertThat(platform.commands.commands.get("greet").spec().permission()).contains("greet");
    }

    @Test
    void apiIsAvailableOnlyBetweenSetupAndShutdown() {
        assertThat(TemplateApi.find()).isEmpty();
        assertThatThrownBy(TemplateApi::get).isInstanceOf(IllegalStateException.class);

        runtime.setup();
        TemplateApi api = TemplateApi.get();
        assertThat(api.apiVersion()).isEqualTo(TemplateApi.VERSION);
        assertThat(api.greetings()).isInstanceOf(GreetingApi.class);

        runtime.shutdown();
        assertThat(TemplateApi.find()).isEmpty();
    }

    @Test
    void otherModsCanCancelThroughTheApiEvents() {
        runtime.setup();
        PlayerInfo alice = platform.players.join("Alice");
        platform.players.join("Bob");
        TemplateApi.get().events().subscribe(GreetingSending.class, GreetingSending::cancel);

        var result = TemplateApi.get().greetings().greet(alice, "Bob");

        assertThat(result.error().code()).isEqualTo("Greeting.Cancelled");
    }

    @Test
    void modPlatformsBindOnlyWhenTheirModIsLoadedAndFailuresStayIsolated() {
        platform.mods.loaded.add(TestModPlatforms.WORKING);
        platform.mods.loaded.add(TestModPlatforms.BROKEN);
        platform.settings.settings = new ModSettings(true, "Welcome to %server%, {player}!", "hi");
        runtime.setup();

        runtime.start();
        PlayerInfo alice = platform.players.join("Alice");
        platform.connectedPublisher.publish(new PlayerJoined(alice));

        assertThat(platform.messenger.textsTo(alice.id())).containsExactly("Welcome to TestServer, Alice!");
        assertThat(platform.log.contains("Integration with Test:Broken failed")).isTrue();
        assertThat(platform.log.contains("HelpChat:PlaceholderAPI is not installed"))
                .isTrue();
        assertThat(platform.log.contains("Placeholders are available")).isTrue();
    }

    @Test
    void tasksAreScheduledAndRunOnceMoreAtShutdown() {
        runtime.setup();
        runtime.start();

        assertThat(platform.scheduler.entries).hasSize(1);
        platform.scheduler.runAll();
        assertThat(platform.playerData.flushes).isEqualTo(1);

        runtime.shutdown();
        assertThat(platform.scheduler.entries.getFirst().cancelled).isTrue();
        assertThat(platform.playerData.flushes).isEqualTo(2);
    }
}
