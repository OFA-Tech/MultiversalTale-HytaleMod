package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.api.LaunchBasesApi;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.base.BaseResult.End;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSender;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseSite;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.place.LaunchBaseStore;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

/** {@link LaunchBaseCommand} run through its real entry, and {@link LaunchBasesApi} via {@link LaunchBaseModule}. */
class LaunchBaseCommandTest {

    private static final PlayerId ADMIN = PlayerId.of(java.util.UUID.randomUUID());
    private static final String WORLD = "default";

    private final FakeMessenger messenger = new FakeMessenger();
    private final Site site = new Site();
    private final Claims claims = new Claims();
    private final Store store = new Store();
    private boolean allowed = true;
    private boolean placeHere = true;

    private LaunchBases bases() {
        LaunchBases bases = new LaunchBases(site, store, new LaunchBases.Around() {
            @Override
            public boolean allowed(PlayerId player) {
                return allowed;
            }

            @Override
            public Optional<Spot> feet(PlayerId player) {
                return Optional.of(new Spot(WORLD, 0.5, 64, 0.5));
            }

            @Override
            public boolean place(String world) {
                return placeHere;
            }

            @Override
            public boolean needsAir(String world) {
                return false;
            }
        });
        bases.claims(claims);
        return bases;
    }

    private LaunchBaseModule module() {
        LaunchBaseModule module = new LaunchBaseModule(
                site,
                store,
                // No places of ours; the main world still accepts a base.
                net.ofatech.multiversaltale.application.place.Places.withoutOwners(
                        () -> new PlaceCatalog(List.of(), List.of())),
                null,
                movers(),
                (player, node) -> allowed,
                (player, key) -> Lang.read("en-US").getOrDefault(key, key),
                messenger);
        Map<Class<?>, Object> offered = new HashMap<>();
        offered.put(LaunchBaseClaims.class, claims);
        module.start(new ModuleContext(
                new Capabilities() {
                    @Override
                    public <T> Optional<T> find(Class<T> capability) {
                        return Optional.ofNullable(offered.get(capability)).map(capability::cast);
                    }
                },
                null,
                null,
                null,
                null));
        return module;
    }

    private LaunchBaseCommand command() {
        return new LaunchBaseCommand(module());
    }

    private CommandContext context(String action) {
        return new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(new PlayerInfo(ADMIN, "Admin"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of(action);
            }
        };
    }

    private void run(LaunchBaseCommand command, String action) {
        command.execute(context(action));
    }

    private List<String> told() {
        return messenger.textsTo(ADMIN);
    }

    private Movers movers() {
        return new Movers() {
            @Override
            public Optional<Spot> feet(PlayerId player) {
                return Optional.of(new Spot(WORLD, 0.5, 64, 0.5));
            }

            @Override
            public CompletableFuture<Optional<Spot>> near(Spot spot) {
                return CompletableFuture.completedFuture(Optional.empty());
            }

            @Override
            public CompletableFuture<Optional<Spot>> entrance(String world, boolean ground) {
                return CompletableFuture.completedFuture(Optional.empty());
            }

            @Override
            public CompletableFuture<Optional<Spot>> mainEntrance() {
                return CompletableFuture.completedFuture(Optional.empty());
            }

            @Override
            public void whenPlaced(Rule rule) {}

            @Override
            public CompletableFuture<Void> move(PlayerId player, Spot to) {
                return CompletableFuture.failedFuture(new IllegalStateException("no travel here"));
            }
        };
    }

    private void placeBase(LaunchBaseModule module) {
        assertEquals(End.PLACED, module.place(ADMIN).join().end());
    }

    @Test
    void theCommandAloneShowsUsage() {
        LaunchBaseCommand command = command();
        assertThat(runText(command, "")).contains("/launchbase place | remove | remove confirm");
        assertTrue(store.all().isEmpty());
    }

    @Test
    void theCommandPlacesABaseBesideTheAdmin() {
        LaunchBaseCommand command = command();
        run(command, "place");
        assertThat(told()).containsExactly("Launch base placed.");
        assertEquals(1, store.all().size());
        assertEquals(LaunchBase.State.STANDING, store.all().getFirst().state());
        assertFalse(site.blocks.isEmpty());
        assertEquals(1, claims.held.size());
    }

    @Test
    void theCommandRemoveAsksFirstAndRemovesNothing() {
        LaunchBaseModule module = module();
        LaunchBaseCommand command = new LaunchBaseCommand(module);
        placeBase(module);
        messenger.sent.clear();
        int blocksBefore = site.blocks.size();

        run(command, "remove");

        assertThat(told()).containsExactly("Remove this launch base? Press again, or type /launchbase remove confirm.");
        assertEquals(blocksBefore, site.blocks.size());
        assertEquals(1, store.all().size());
        assertEquals(1, claims.held.size());
    }

    @Test
    void theCommandRemoveConfirmRemovesTheBase() {
        LaunchBaseModule module = module();
        LaunchBaseCommand command = new LaunchBaseCommand(module);
        placeBase(module);
        messenger.sent.clear();

        run(command, "remove confirm");

        assertThat(told()).containsExactly("Launch base removed.");
        assertTrue(site.blocks.isEmpty());
        assertTrue(claims.held.isEmpty());
        assertTrue(store.all().isEmpty());
    }

    @Test
    void theCommandPlaceIsRefusedWithoutThePermission() {
        allowed = false;
        try {
            LaunchBaseCommand command = command();
            run(command, "place");
            assertThat(told()).containsExactly("You may not place or remove launch bases.");
            assertTrue(store.all().isEmpty());
        } finally {
            allowed = true;
        }
    }

    @Test
    void launchBaseListEmptyBeforePlacedAndEmptyAfterConfirmedRemove() {
        LaunchBaseModule module = module();
        LaunchBasesApi api = new LaunchBaseService(module);

        assertThat(api.list()).isEmpty();

        assertThat(api.place(ADMIN).join().end()).isEqualTo(End.PLACED);
        LaunchBase base = store.all().getFirst();
        assertThat(api.list()).containsExactly(base);

        assertThat(api.remove(ADMIN, true).join().end()).isEqualTo(End.REMOVED);
        assertThat(api.list()).isEmpty();
    }

    @Test
    void theCommandRemoveIsRefusedWithoutThePermission() {
        allowed = false;
        try {
            LaunchBaseModule module = module();
            LaunchBaseCommand command = new LaunchBaseCommand(module);
            run(command, "remove");
            assertThat(told()).containsExactly("You may not place or remove launch bases.");
            assertTrue(store.all().isEmpty());
        } finally {
            allowed = true;
        }
    }

    @Test
    void theApiPlaceIsRefusedWithoutThePermission() {
        allowed = false;
        try {
            LaunchBaseModule module = module();
            assertEquals(End.NOT_ALLOWED, module.place(ADMIN).join().end());
            assertTrue(store.all().isEmpty());
        } finally {
            allowed = true;
        }
    }

    @Test
    void theApiRemoveIsRefusedWithoutThePermission() {
        allowed = false;
        try {
            LaunchBaseModule module = module();
            assertEquals(End.NOT_ALLOWED, module.remove(ADMIN, true).join().end());
            assertTrue(store.all().isEmpty());
        } finally {
            allowed = true;
        }
    }

    @Test
    void theApiRemoveWithoutConfirmOnlyAsksAndRemovesNothing() {
        LaunchBaseModule module = module();
        placeBase(module);
        int blocksBefore = site.blocks.size();

        assertEquals(End.ASK, module.remove(ADMIN, false).join().end());

        assertEquals(blocksBefore, site.blocks.size());
        assertEquals(1, store.all().size());
        assertEquals(1, claims.held.size());
    }

    private static String runText(LaunchBaseCommand command, String action) {
        return command.execute(context0(action)).value().text().orElse("");
    }

    private static CommandContext context0(String action) {
        return new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(new PlayerInfo(ADMIN, "Admin"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return Optional.of(action);
            }
        };
    }

    private static final class Site implements LaunchBaseSite {
        private final Map<net.ofatech.multiversaltale.domain.model.room.Cell, String> blocks = new HashMap<>();
        private boolean open = true;

        @Override
        public OptionalInt heading(PlayerId player) {
            return OptionalInt.of(0);
        }

        @Override
        public boolean mainWorld(String world) {
            return true;
        }

        @Override
        public CompletableFuture<Optional<Map<net.ofatech.multiversaltale.domain.model.room.Cell, Block>>> read(
                String world, java.util.Collection<net.ofatech.multiversaltale.domain.model.room.Cell> cells) {
            if (!open) {
                return CompletableFuture.completedFuture(Optional.empty());
            }
            Map<net.ofatech.multiversaltale.domain.model.room.Cell, Block> found = new HashMap<>();
            for (net.ofatech.multiversaltale.domain.model.room.Cell cell : cells) {
                boolean ground = cell.y() == 63;
                found.put(cell, new Block(blocks.getOrDefault(cell, ground ? "Soil_Grass" : ""), ground));
            }
            return CompletableFuture.completedFuture(Optional.of(found));
        }

        @Override
        public CompletableFuture<Boolean> build(
                String world, List<net.ofatech.multiversaltale.domain.model.base.BasePlan.Part> parts, int facing) {
            for (net.ofatech.multiversaltale.domain.model.base.BasePlan.Part part : parts) {
                blocks.put(part.part(), part.block());
            }
            return CompletableFuture.completedFuture(true);
        }

        @Override
        public CompletableFuture<Boolean> empty(
                String world, List<net.ofatech.multiversaltale.domain.model.room.Cell> cells) {
            for (net.ofatech.multiversaltale.domain.model.room.Cell cell : cells) {
                // As the game does: taking a door away takes both of its cells.
                if (net.ofatech.multiversaltale.domain.model.base.BasePlan.DOOR.equals(blocks.remove(cell))) {
                    blocks.remove(
                            new net.ofatech.multiversaltale.domain.model.room.Cell(cell.x(), cell.y() + 1, cell.z()),
                            net.ofatech.multiversaltale.domain.model.base.BasePlan.DOOR);
                }
            }
            return CompletableFuture.completedFuture(true);
        }
    }

    private static final class Claims implements LaunchBaseClaims {
        private final Map<String, String> held = new HashMap<>();
        private int made;

        @Override
        public Optional<String> create(
                String name,
                String world,
                java.util.Collection<net.ofatech.multiversaltale.domain.model.room.Cell> cells) {
            String id = "claim-" + ++made;
            held.put(id, name);
            return Optional.of(id);
        }

        @Override
        public Optional<String> find(String name, String world) {
            return held.entrySet().stream()
                    .filter(entry -> entry.getValue().equals(name))
                    .map(Map.Entry::getKey)
                    .findFirst();
        }

        @Override
        public boolean release(String claimId) {
            held.remove(claimId);
            return true;
        }
    }

    private static final class Store implements LaunchBaseStore {
        private final Map<String, LaunchBase> saved = new LinkedHashMap<>();

        @Override
        public boolean readable() {
            return true;
        }

        @Override
        public List<LaunchBase> all() {
            return new ArrayList<>(saved.values());
        }

        @Override
        public boolean keep(LaunchBase base) {
            saved.put(base.id(), base);
            return true;
        }

        @Override
        public boolean forget(String id) {
            saved.remove(id);
            return true;
        }
    }
}
