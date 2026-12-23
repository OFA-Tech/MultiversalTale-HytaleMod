package net.ofatech.hytaletemplate.application.greeting;

import com.google.auto.service.AutoService;
import java.time.Instant;
import java.util.Optional;
import net.ofatech.hytaletemplate.api.GreetingApi;
import net.ofatech.hytaletemplate.domain.event.GreetingSending;
import net.ofatech.hytaletemplate.domain.event.GreetingSent;
import net.ofatech.hytaletemplate.domain.model.Greeting;
import net.ofatech.hytaletemplate.domain.model.ModSettings;
import net.ofatech.hytaletemplate.domain.model.PlayerId;
import net.ofatech.hytaletemplate.domain.model.PlayerInfo;
import net.ofatech.hytaletemplate.domain.ports.capability.Placeholders;
import net.ofatech.hytaletemplate.domain.ports.config.SettingsProvider;
import net.ofatech.hytaletemplate.domain.ports.event.EventPublisher;
import net.ofatech.hytaletemplate.domain.ports.game.Messenger;
import net.ofatech.hytaletemplate.domain.ports.game.PlayerData;
import net.ofatech.hytaletemplate.domain.ports.game.Players;
import net.ofatech.hytaletemplate.domain.ports.platform.Capabilities;
import net.ofatech.hytaletemplate.domain.ports.system.Clock;
import net.ofatech.hytaletemplate.domain.result.Error;
import net.ofatech.hytaletemplate.domain.result.Result;

@AutoService(GreetingApi.class)
public final class GreetingService implements GreetingApi {

    static final String LAST_GREETED_AT = "greeting.lastGreetedAt";

    private final Players players;
    private final Messenger messenger;
    private final PlayerData playerData;
    private final SettingsProvider settings;
    private final Capabilities capabilities;
    private final EventPublisher events;
    private final Clock clock;

    public GreetingService(
            Players players,
            Messenger messenger,
            PlayerData playerData,
            SettingsProvider settings,
            Capabilities capabilities,
            EventPublisher events,
            Clock clock) {
        this.players = players;
        this.messenger = messenger;
        this.playerData = playerData;
        this.settings = settings;
        this.capabilities = capabilities;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public Result<Greeting> greet(PlayerInfo sender, String targetName) {
        if (targetName == null || targetName.isBlank()) {
            return Result.failure(Error.validation("Greeting.EmptyTarget", "Tell me who to greet."));
        }
        Optional<PlayerInfo> found = players.findByName(targetName.trim());
        if (found.isEmpty()) {
            return Result.failure(
                    Error.notFound("Greeting.PlayerNotFound", "No online player is named " + targetName.trim() + "."));
        }
        PlayerInfo target = found.get();
        if (target.id().equals(sender.id())) {
            return Result.failure(Error.validation("Greeting.Self", "You cannot greet yourself."));
        }

        String text = settings.current()
                .greetingFormat()
                .replace("{sender}", sender.name())
                .replace("{target}", target.name());
        GreetingSending sending = events.publish(
                new GreetingSending(new Greeting(sender, target, resolvePlaceholders(target.id(), text), clock.now())));
        if (sending.isCancelled()) {
            return Result.failure(Error.forbidden("Greeting.Cancelled", "This greeting was blocked."));
        }

        Greeting greeting = sending.greeting();
        messenger.send(target.id(), greeting.text());
        playerData.put(target.id(), LAST_GREETED_AT, greeting.sentAt().toString());
        events.publish(new GreetingSent(greeting));
        return Result.success(greeting);
    }

    @Override
    public boolean hasBeenGreeted(PlayerId player) {
        return playerData.get(player, LAST_GREETED_AT).isPresent();
    }

    @Override
    public Optional<Instant> lastGreetedAt(PlayerId player) {
        return playerData.get(player, LAST_GREETED_AT).map(Instant::parse);
    }

    public void welcome(PlayerInfo player) {
        ModSettings current = settings.current();
        if (!current.welcomeEnabled()) {
            return;
        }
        String text = current.welcomeMessage().replace("{player}", player.name());
        messenger.send(player.id(), resolvePlaceholders(player.id(), text));
    }

    private String resolvePlaceholders(PlayerId player, String text) {
        return capabilities
                .find(Placeholders.class)
                .map(placeholders -> placeholders.resolve(player, text))
                .orElse(text);
    }
}
