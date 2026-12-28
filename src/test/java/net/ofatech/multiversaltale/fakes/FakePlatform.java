package net.ofatech.multiversaltale.fakes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BasePlan;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.command.CommandRegistrar;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerBlocks;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.Breathing;
import net.ofatech.multiversaltale.domain.ports.game.CallMarkers;
import net.ofatech.multiversaltale.domain.ports.game.Crops;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies;
import net.ofatech.multiversaltale.domain.ports.game.GravityBlocks;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseSite;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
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
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayouts;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;
import net.ofatech.multiversaltale.domain.ports.game.Thrusters;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;
import net.ofatech.multiversaltale.domain.ports.place.LaunchBaseStore;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;
import net.ofatech.multiversaltale.domain.ports.place.SkyFiles;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.place.WorldIds;
import net.ofatech.multiversaltale.domain.ports.place.WorldJumps;
import net.ofatech.multiversaltale.domain.ports.place.WorldOpener;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;
import net.ofatech.multiversaltale.domain.ports.platform.Platform;
import net.ofatech.multiversaltale.domain.ports.platform.PortBinder;
import net.ofatech.multiversaltale.domain.ports.system.Clock;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.domain.ports.system.Workers;

/** In-memory host used instead of Hytale in tests. */
public final class FakePlatform implements Platform {

    public final RecordingLog log = new RecordingLog();
    public final FakeClock clock = new FakeClock();
    public final FakeGravityBlocks gravity = new FakeGravityBlocks();
    public final NoAirMakerBlocks airMakers = new NoAirMakerBlocks();
    public Floating.Turn floating;
    public final FakePlayers players = new FakePlayers();
    public final PlayerTime playerTime = new FakePlayerTime();
    public final FakeMessenger messenger = new FakeMessenger();
    public final FakePlayerData playerData = new FakePlayerData();
    public final FakeScheduler scheduler = new FakeScheduler();
    public final FakeCommandRegistrar commands = new FakeCommandRegistrar();
    public final FakeModLookup mods = new FakeModLookup();
    public final FakeBreathing breathing = new FakeBreathing();
    public final FakeCrops crops = new FakeCrops();
    public final List<Consumer<LivingBody>> turns = new ArrayList<>();
    public EventPublisher connectedPublisher;
    public Purse purse = new Purse() {
        @Override
        public CompletableFuture<Boolean> has(PlayerId player, int ironBars, int copperBars) {
            return CompletableFuture.completedFuture(false);
        }

        @Override
        public CompletableFuture<Boolean> take(PlayerId player, int ironBars, int copperBars) {
            return CompletableFuture.completedFuture(false);
        }
    };
    public StationDeck stationDeck = new StationDeck() {
        @Override
        public CompletableFuture<Outcome> place(Spot middle) {
            return CompletableFuture.completedFuture(Outcome.UNKNOWN);
        }

        @Override
        public CompletableFuture<Void> remove(Spot middle) {
            return CompletableFuture.completedFuture(null);
        }
    };
    public LaunchBaseSite launchBaseSite = new LaunchBaseSite() {
        @Override
        public OptionalInt heading(PlayerId player) {
            return OptionalInt.empty();
        }

        @Override
        public boolean mainWorld(String world) {
            return false;
        }

        @Override
        public CompletableFuture<Optional<Map<Cell, Block>>> read(String world, Collection<Cell> cells) {
            return CompletableFuture.completedFuture(Optional.empty());
        }

        @Override
        public CompletableFuture<Boolean> build(String world, List<BasePlan.Part> parts, int facing) {
            return CompletableFuture.completedFuture(false);
        }

        @Override
        public CompletableFuture<Boolean> empty(String world, List<Cell> cells) {
            return CompletableFuture.completedFuture(false);
        }
    };
    public LaunchBaseClaims launchBaseClaims = new LaunchBaseClaims() {
        @Override
        public Optional<String> create(String name, String world, Collection<Cell> cells) {
            return Optional.empty();
        }

        @Override
        public Optional<String> find(String name, String world) {
            return Optional.empty();
        }

        @Override
        public boolean release(String claimId) {
            return false;
        }
    };
    public LaunchBaseStore launchBaseStore = new LaunchBaseStore() {
        @Override
        public boolean readable() {
            return true;
        }

        @Override
        public List<LaunchBase> all() {
            return List.of();
        }

        @Override
        public boolean keep(LaunchBase base) {
            return false;
        }

        @Override
        public boolean forget(String id) {
            return false;
        }
    };
    public PlacesDisplay placesDisplay = (player, screen) -> {};
    public StationStore stationStore = new StationStore() {
        @Override
        public List<Station> all() {
            return List.of();
        }

        @Override
        public int skipSpot(IntPredicate fits) {
            return FULL;
        }

        @Override
        public OptionalInt takeSpot(IntPredicate fits) {
            return OptionalInt.empty();
        }

        @Override
        public boolean save(Station station) {
            return false;
        }

        @Override
        public boolean saveAll(List<Station> changed) {
            return false;
        }

        @Override
        public boolean remove(String id) {
            return false;
        }

        @Override
        public boolean readable() {
            return true;
        }
    };
    public StationClaims stationClaims = new StationClaims() {
        @Override
        public boolean working() {
            return false;
        }

        @Override
        public Optional<String> create(String name, String world, int blockX, int blockZ) {
            return Optional.empty();
        }

        @Override
        public Optional<String> find(String name, String world, int blockX, int blockZ) {
            return Optional.empty();
        }

        @Override
        public boolean keep(Station station) {
            return false;
        }

        @Override
        public boolean release(String claimId) {
            return false;
        }
    };
    public Movers movers = new NoMovers();
    public SpaceLayouts spaceLayouts = (world, space) -> {
        throw new UnsupportedOperationException("no open space in this test");
    };
    public PlaceSource sheets = () -> new PlaceCatalog(List.of(), List.of());

    @Override
    public String name() {
        return "Fake";
    }

    @Override
    public void bind(PortBinder binder) {
        binder.bind(Log.class, log);
        binder.bind(Clock.class, clock);
        binder.bind(Workers.class, Runnable::run);
        binder.bind(Players.class, players);
        binder.bind(Messenger.class, messenger);
        binder.bind(Translations.class, (player, key) -> key);
        binder.bind(Permissions.class, (player, node) -> true);
        binder.bind(PlayerData.class, playerData);
        binder.bind(Scheduler.class, scheduler);
        binder.bind(CommandRegistrar.class, commands);
        binder.bind(ModLookup.class, mods);
        binder.bind(Breathing.class, breathing);
        binder.bind(Bodies.class, turns::add);
        binder.bind(PlayerTime.class, playerTime);
        binder.bind(Crops.class, crops);
        binder.bind(AirMakerBlocks.class, airMakers);
        binder.bind(GravityBlocks.class, gravity);
        binder.bind(Floating.class, turn -> floating = turn);
        binder.bind(LooseThings.class, turn -> {});
        binder.bind(Movers.class, movers);
        binder.bind(Thrusters.class, action -> {});
        binder.bind(GhostBodies.class, new GhostBodies() {
            @Override
            public void onDeath(
                    Predicate<Death> becomesGhost, Consumer<Death> entered, Consumer<Death> noteWorldDeath) {}

            @Override
            public void onLost(Consumer<PlayerId> lost) {}

            @Override
            public void everySecond(Consumer<Ghost> turn) {}

            @Override
            public void atJoin(Predicate<PlayerId> wasGhost) {}

            @Override
            public CompletableFuture<Boolean> revive(PlayerId player, Runnable out) {
                return CompletableFuture.completedFuture(false);
            }

            @Override
            public boolean online(PlayerId player) {
                return false;
            }

            @Override
            public void release() {}
        });
        binder.bind(CallMarkers.class, calls -> {});
        binder.bind(OpenSpaceMarkers.class, elsewhere -> {});
        binder.bind(RealmViews.class, new FakeRealmViews());
        binder.bind(RealmPortals.class, new FakeRealmPortals());
        binder.bind(WorldOpener.class, place -> CompletableFuture.completedFuture(null));
        binder.bind(
                net.ofatech.multiversaltale.domain.ports.game.MoonPictures.class,
                new net.ofatech.multiversaltale.domain.ports.game.MoonPictures() {
                    @Override
                    public void show(
                            net.ofatech.multiversaltale.domain.model.PlayerId player,
                            java.util.Map<Integer, net.ofatech.multiversaltale.domain.model.sky.MoonPhase> bySlot) {}

                    @Override
                    public void restore(net.ofatech.multiversaltale.domain.model.PlayerId player) {}
                });
        binder.bind(PlacesDisplay.class, placesDisplay);
        binder.bind(net.ofatech.multiversaltale.domain.ports.game.SpaceDisplay.class, (player, screen) -> {});
        binder.bind(Purse.class, purse);
        binder.bind(StationDeck.class, stationDeck);
        binder.bind(LaunchBaseSite.class, launchBaseSite);
        binder.bind(LaunchBaseStore.class, launchBaseStore);
        binder.bind(SpaceLayouts.class, spaceLayouts);
        binder.bind(StationStore.class, stationStore);
        binder.bind(OwnWorlds.class, world -> false);
        binder.bind(WorldIds.class, new FakeWorldIds());
        binder.bind(WorldOwners.class, WorldOwners.NONE);
        binder.bind(WorldClocks.class, new FakeWorldClocks());
        binder.bind(WorldJumps.class, new FakeWorldJumps());
        binder.bind(net.ofatech.multiversaltale.domain.ports.game.SkyWorlds.class, new FakeSkyWorlds());
        binder.bind(PlaceSource.class, sheets);
        binder.bind(SkyFiles.class, new FakeSkyFiles());
        binder.bind(
                net.ofatech.multiversaltale.domain.ports.place.ZoneFiles.class,
                new net.ofatech.multiversaltale.infrastructure.persistence.JsonSkyFiles(
                        java.nio.file.Path.of("build", "no-zones"), log));
        binder.bind(net.ofatech.multiversaltale.domain.ports.place.OreBudget.class, now -> false);
        binder.bind(
                net.ofatech.multiversaltale.domain.ports.game.BlockNames.class, block -> java.util.Optional.empty());
    }

    @Override
    public void connect(EventPublisher publisher) {
        connectedPublisher = publisher;
    }
}
