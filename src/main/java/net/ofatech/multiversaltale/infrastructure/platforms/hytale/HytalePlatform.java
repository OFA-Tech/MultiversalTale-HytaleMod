package net.ofatech.multiversaltale.infrastructure.platforms.hytale;

import com.hypixel.hytale.server.core.asset.LoadAssetEvent;
import com.hypixel.hytale.server.core.event.events.PrepareUniverseEvent;
import com.hypixel.hytale.server.core.event.events.ShutdownEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.Universe;
import net.ofatech.multiversaltale.domain.model.danger.SuitKinds;
import net.ofatech.multiversaltale.domain.ports.command.CommandRegistrar;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerBlocks;
import net.ofatech.multiversaltale.domain.ports.game.BlockNames;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.Breathing;
import net.ofatech.multiversaltale.domain.ports.game.CallMarkers;
import net.ofatech.multiversaltale.domain.ports.game.Crops;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies;
import net.ofatech.multiversaltale.domain.ports.game.GravityBlocks;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseSite;
import net.ofatech.multiversaltale.domain.ports.game.LooseThings;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.OpenSpaceMarkers;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.PlacesDisplay;
import net.ofatech.multiversaltale.domain.ports.game.PlayerData;
import net.ofatech.multiversaltale.domain.ports.game.PlayerTime;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.Purse;
import net.ofatech.multiversaltale.domain.ports.game.RealmPortals;
import net.ofatech.multiversaltale.domain.ports.game.RealmViews;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.game.SpaceDisplay;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayouts;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;
import net.ofatech.multiversaltale.domain.ports.game.Thrusters;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;
import net.ofatech.multiversaltale.domain.ports.place.LaunchBaseStore;
import net.ofatech.multiversaltale.domain.ports.place.OreBudget;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;
import net.ofatech.multiversaltale.domain.ports.place.SkyFiles;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.place.WorldIds;
import net.ofatech.multiversaltale.domain.ports.place.WorldJumps;
import net.ofatech.multiversaltale.domain.ports.place.WorldOpener;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;
import net.ofatech.multiversaltale.domain.ports.place.ZoneFiles;
import net.ofatech.multiversaltale.domain.ports.platform.Platform;
import net.ofatech.multiversaltale.domain.ports.platform.PortBinder;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.domain.ports.system.Workers;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonLaunchBaseStore;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonOreBudget;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonPlayerDataStore;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonSkyFiles;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonStationStore;
import net.ofatech.multiversaltale.infrastructure.persistence.OwnerFiles;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.command.HytaleCommandRegistrar;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.event.HytaleGameEvents;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.log.HytaleLog;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.mods.HytaleModLookup;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleBodies;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleBreathing;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleCallMarkers;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleFloating;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleGhosts;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleLooseThings;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleMessenger;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleMovers;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleOpenSpaceMarkers;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytalePermissions;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytalePlacesDisplay;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytalePlayerTime;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytalePlayers;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytalePurse;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleRealmPortals;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleRealmViews;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleSpaceDisplay;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleThrusters;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.player.HytaleTranslations;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.room.HytaleAirMakers;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleBlockNames;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleCrops;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleGravity;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleJumps;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleLaunchBaseSite;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleSavedRules;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleScheduler;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleSkyWorlds;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleStationDeck;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleWorldClocks;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.world.HytaleWorldOpener;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import net.ofatech.multiversaltale.infrastructure.system.OwnThreadWorkers;
import net.ofatech.multiversaltale.infrastructure.system.SystemClock;

/** Translates the Hytale server API into our ports. Built from the plugin instance. */
public final class HytalePlatform implements Platform {

    private final JavaPlugin plugin;

    public HytalePlatform(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "Hytale";
    }

    @Override
    public void bind(PortBinder binder) {
        Log log = new HytaleLog(plugin.getLogger());
        HytalePlayers players = new HytalePlayers();
        binder.bind(Log.class, log);
        binder.bind(Clock.class, new SystemClock());
        binder.bind(Workers.class, new OwnThreadWorkers());
        binder.bind(Players.class, players);
        binder.bind(Messenger.class, new HytaleMessenger());
        binder.bind(Translations.class, new HytaleTranslations());
        binder.bind(Permissions.class, new HytalePermissions());
        binder.bind(Scheduler.class, new HytaleScheduler(plugin.getTaskRegistry(), log));
        binder.bind(
                PlayerData.class,
                new JsonPlayerDataStore(plugin.getDataDirectory().resolve("players.json"), log));
        binder.bind(
                CommandRegistrar.class,
                new HytaleCommandRegistrar(plugin.getCommandRegistry(), plugin.getBasePermission(), log));
        binder.bind(ModLookup.class, new HytaleModLookup());
        SuitKinds suits = new SuitKinds(log);
        binder.bind(SuitKinds.class, suits);
        HytaleBodies bodies = new HytaleBodies(plugin.getEntityStoreRegistry(), suits, log);
        binder.bind(Bodies.class, bodies);
        binder.bind(PlayerTime.class, new HytalePlayerTime());
        binder.bind(
                GhostBodies.class,
                new HytaleGhosts(plugin.getEntityStoreRegistry(), plugin.getEventRegistry(), bodies, log));
        binder.bind(Breathing.class, new HytaleBreathing(plugin.getEntityStoreRegistry(), suits));
        binder.bind(Floating.class, new HytaleFloating(plugin.getEntityStoreRegistry()));
        binder.bind(LooseThings.class, new HytaleLooseThings(plugin.getEntityStoreRegistry()));
        binder.bind(Movers.class, new HytaleMovers(plugin.getEventRegistry()));
        binder.bind(PlacesDisplay.class, new HytalePlacesDisplay(log));
        binder.bind(SpaceDisplay.class, new HytaleSpaceDisplay(log));
        binder.bind(Purse.class, new HytalePurse());
        binder.bind(StationDeck.class, new HytaleStationDeck());
        binder.bind(LaunchBaseSite.class, new HytaleLaunchBaseSite());
        binder.bind(LaunchBaseStore.class, new JsonLaunchBaseStore(plugin.getDataDirectory(), log));
        binder.bind(SpaceLayouts.class, new OneWorldLayouts(plugin.getDataDirectory(), log));
        binder.bind(StationStore.class, new JsonStationStore(plugin.getDataDirectory(), log));
        binder.bind(Thrusters.class, new HytaleThrusters(plugin, suits));
        binder.bind(RealmPortals.class, new HytaleRealmPortals(plugin));
        binder.bind(CallMarkers.class, new HytaleCallMarkers(plugin.getEventRegistry()));
        HytaleOpenSpaceMarkers spaceMarkers = new HytaleOpenSpaceMarkers(plugin.getEventRegistry());
        binder.bind(OpenSpaceMarkers.class, spaceMarkers);
        binder.bind(
                RealmViews.class,
                new HytaleRealmViews(plugin.getEntityStoreRegistry(), plugin.getEventRegistry(), spaceMarkers));
        binder.bind(AirMakerBlocks.class, new HytaleAirMakers(plugin));
        binder.bind(GravityBlocks.class, new HytaleGravity(plugin));
        OwnerFiles owners = new OwnerFiles(
                world -> Universe.get().validateWorldPath(world),
                world -> Universe.get().getWorld(world) != null);
        binder.bind(WorldOwners.class, owners);
        HytaleWorldOpener worlds = new HytaleWorldOpener(plugin.getIdentifier(), owners, log);
        worlds.keepBrokenWorldsClosed(plugin.getEventRegistry());
        binder.bind(WorldOpener.class, worlds);
        binder.bind(OwnWorlds.class, worlds);
        binder.bind(WorldIds.class, worlds);
        binder.bind(WorldClocks.class, new HytaleWorldClocks(log));
        HytaleJumps jumps = new HytaleJumps(log);
        // After the asset packs, and before Hytale reads the saved worlds, which may name these rules. A mod loaded
        // into a running server gets neither this nor our part of world saving, and leaves the jumps alone.
        plugin.getEventRegistry()
                .register(LoadAssetEvent.PRIORITY_LOAD_LATE, LoadAssetEvent.class, event -> jumps.preload());
        saveWorldsWithoutOurRules();
        // Before the worlds are saved for the last time: the next start may be without this mod.
        plugin.getEventRegistry()
                .register(ShutdownEvent.DISCONNECT_PLAYERS, ShutdownEvent.class, event -> jumps.release());
        binder.bind(WorldJumps.class, jumps);
        binder.bind(net.ofatech.multiversaltale.domain.ports.game.MoonPictures.class, new HytaleMoonPictures());
        binder.bind(SkyWorlds.class, new HytaleSkyWorlds(log));
        binder.bind(Crops.class, new HytaleCrops(plugin.getEventRegistry(), log));
        binder.bind(
                PlaceSource.class,
                new PlaceFiles(PlaceFiles.shipped(), plugin.getDataDirectory().resolve("places"), log));
        JsonSkyFiles files = new JsonSkyFiles(plugin.getDataDirectory(), log);
        binder.bind(SkyFiles.class, files);
        binder.bind(ZoneFiles.class, files);
        binder.bind(OreBudget.class, new JsonOreBudget(plugin.getDataDirectory(), log));
        binder.bind(BlockNames.class, new HytaleBlockNames());
    }

    /** Every save of a world goes through this. Hytale asks who saves once, at start, with an event it calls deprecated. */
    @SuppressWarnings("deprecation")
    private void saveWorldsWithoutOurRules() {
        plugin.getEventRegistry()
                .register(
                        PrepareUniverseEvent.class,
                        event -> event.setWorldConfigProvider(new HytaleSavedRules(event.getWorldConfigProvider())));
    }

    @Override
    public void connect(EventPublisher publisher) {
        new HytaleGameEvents(plugin.getEventRegistry(), publisher).register();
    }
}
