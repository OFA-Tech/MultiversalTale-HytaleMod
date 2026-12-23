package net.ofatech.hytaletemplate.fakes;

import net.ofatech.hytaletemplate.domain.ports.command.CommandRegistrar;
import net.ofatech.hytaletemplate.domain.ports.config.SettingsProvider;
import net.ofatech.hytaletemplate.domain.ports.event.EventPublisher;
import net.ofatech.hytaletemplate.domain.ports.game.Messenger;
import net.ofatech.hytaletemplate.domain.ports.game.Permissions;
import net.ofatech.hytaletemplate.domain.ports.game.PlayerData;
import net.ofatech.hytaletemplate.domain.ports.game.Players;
import net.ofatech.hytaletemplate.domain.ports.game.Scheduler;
import net.ofatech.hytaletemplate.domain.ports.mods.ModLookup;
import net.ofatech.hytaletemplate.domain.ports.platform.Platform;
import net.ofatech.hytaletemplate.domain.ports.platform.PortBinder;
import net.ofatech.hytaletemplate.domain.ports.system.Clock;
import net.ofatech.hytaletemplate.domain.ports.system.Log;

/** In-memory host used instead of Hytale in tests. */
public final class FakePlatform implements Platform {

    public final RecordingLog log = new RecordingLog();
    public final FakeClock clock = new FakeClock();
    public final FakeSettings settings = new FakeSettings();
    public final FakePlayers players = new FakePlayers();
    public final FakeMessenger messenger = new FakeMessenger();
    public final FakePlayerData playerData = new FakePlayerData();
    public final FakeScheduler scheduler = new FakeScheduler();
    public final FakeCommandRegistrar commands = new FakeCommandRegistrar();
    public final FakeModLookup mods = new FakeModLookup();
    public EventPublisher connectedPublisher;

    @Override
    public String name() {
        return "Fake";
    }

    @Override
    public void bind(PortBinder binder) {
        binder.bind(Log.class, log);
        binder.bind(Clock.class, clock);
        binder.bind(SettingsProvider.class, settings);
        binder.bind(Players.class, players);
        binder.bind(Messenger.class, messenger);
        binder.bind(Permissions.class, (player, node) -> true);
        binder.bind(PlayerData.class, playerData);
        binder.bind(Scheduler.class, scheduler);
        binder.bind(CommandRegistrar.class, commands);
        binder.bind(ModLookup.class, mods);
    }

    @Override
    public void connect(EventPublisher publisher) {
        connectedPublisher = publisher;
    }
}
