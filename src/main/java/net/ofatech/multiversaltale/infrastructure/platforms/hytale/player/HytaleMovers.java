package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.event.events.player.DrainPlayerFromWorldEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerConnectEvent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import com.hypixel.hytale.server.core.universe.world.storage.GetChunkFlags;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.SafeSpot;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import org.joml.Vector3d;

/** Not seen in game. */
public final class HytaleMovers implements Movers {

    /** Some of Hytale's spawn rules choose a point per player. We want the same one for all. */
    private static final UUID NOBODY = new UUID(0, 0);

    private final EventRegistry events;

    public HytaleMovers(EventRegistry events) {
        this.events = events;
    }

    @Override
    public Optional<Spot> feet(PlayerId player) {
        PlayerRef found = Universe.get().getPlayer(player.value());
        if (found == null || found.getReference() == null || found.getWorldUuid() == null) {
            return Optional.empty();
        }
        World world = Universe.get().getWorld(found.getWorldUuid());
        var position = found.getTransform().getPosition();
        return Optional.ofNullable(world)
                .map(here -> new Spot(here.getName(), position.x(), position.y(), position.z()));
    }

    @Override
    public CompletableFuture<Optional<Spot>> near(Spot spot) {
        World world = Universe.get().getWorld(spot.world());
        return world == null ? nowhere() : search(world, spot, SafeSpot::onGround);
    }

    @Override
    public CompletableFuture<Optional<Spot>> entrance(String world, boolean ground) {
        return entrance(Universe.get().getWorld(world), ground);
    }

    @Override
    public CompletableFuture<Optional<Spot>> mainEntrance() {
        return entrance(Universe.get().getDefaultWorld(), true);
    }

    @Override
    public void whenPlaced(Rule rule) {
        events.registerAsyncGlobal(
                PlayerConnectEvent.class,
                (CompletableFuture<PlayerConnectEvent> joining) ->
                        joining.thenCompose(event -> ask(rule, event.getPlayerRef(), event.getWorld())
                                .thenApplyAsync(spot -> {
                                    spot.ifPresent(to -> {
                                        World world = Universe.get().getWorld(to.world());
                                        if (world != null) {
                                            event.setWorld(world);
                                            event.getHolder()
                                                    .putComponent(
                                                            TransformComponent.getComponentType(),
                                                            new TransformComponent(position(to), new Rotation3f()));
                                        }
                                    });
                                    return event;
                                })));
        events.registerAsyncGlobal(
                DrainPlayerFromWorldEvent.class,
                (CompletableFuture<DrainPlayerFromWorldEvent> leaving) -> leaving.thenCompose(event -> ask(
                                rule,
                                event.getHolder().getComponent(PlayerRef.getComponentType()),
                                event.getDestinationWorld())
                        .thenApplyAsync(spot -> {
                            spot.ifPresent(to -> {
                                World world = Universe.get().getWorld(to.world());
                                if (world != null) {
                                    event.setDestinationWorld(world);
                                    event.setTransform(new Transform(position(to)));
                                }
                            });
                            return event;
                        })));
    }

    private static CompletableFuture<Optional<Spot>> ask(Rule rule, PlayerRef player, World picked) {
        return player == null || picked == null
                ? nowhere()
                : rule.instead(PlayerId.of(player.getUuid()), picked.getName());
    }

    private static Vector3d position(Spot spot) {
        return new Vector3d(spot.x(), spot.y(), spot.z());
    }

    @Override
    public CompletableFuture<Void> move(PlayerId player, Spot to) {
        return move(player, to, () -> true);
    }

    @Override
    public CompletableFuture<Void> move(PlayerId player, Spot to, BooleanSupplier stillAllowed) {
        PlayerRef found = Universe.get().getPlayer(player.value());
        World target = Universe.get().getWorld(to.world());
        var entity = found == null ? null : found.getReference();
        if (entity == null || target == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("The player or the world is gone"));
        }
        var store = entity.getStore();
        CompletableFuture<Void> done = new CompletableFuture<>();
        store.getExternalData().getWorld().execute(() -> {
            try {
                if (!entity.isValid() || store.getComponent(entity, DeathComponent.getComponentType()) != null) {
                    throw new IllegalStateException("The player died or left");
                }
                if (!stillAllowed.getAsBoolean()) {
                    throw new IllegalStateException("The move is no longer allowed");
                }
                Teleport teleport = Teleport.createForPlayer(
                        target, position(to), found.getTransform().getRotation());
                teleport.setOnComplete(done);
                store.addComponent(entity, Teleport.getComponentType(), teleport);
            } catch (RuntimeException e) {
                done.completeExceptionally(e);
            }
        });
        return done;
    }

    private static CompletableFuture<Optional<Spot>> entrance(World world, boolean ground) {
        var spawn = world == null ? null : world.getWorldConfig().getSpawnProvider();
        if (spawn == null) {
            return nowhere();
        }
        return spawn.getSpawnPointAsync(world, NOBODY).thenCompose(point -> {
            var position = point.getPosition();
            Spot wanted = new Spot(world.getName(), position.x(), position.y(), position.z());
            return search(world, wanted, ground ? SafeSpot::onGround : SafeSpot::floating);
        });
    }

    /** Hytale loads blocks in cubes, and reads cubes that are not loaded as empty. So all of them are loaded first. */
    private static CompletableFuture<Optional<Spot>> search(
            World world, Spot wanted, BiFunction<SafeSpot.Blocks, Spot, Optional<Spot>> rule) {
        List<CompletableFuture<?>> cubes = new ArrayList<>();
        for (int x = cube(wanted.x() - SafeSpot.SIDE); x <= cube(wanted.x() + SafeSpot.SIDE); x++) {
            for (int z = cube(wanted.z() - SafeSpot.SIDE); z <= cube(wanted.z() + SafeSpot.SIDE); z++) {
                for (int y = cube(wanted.y() - SafeSpot.DOWN - 1); y <= cube(wanted.y() + SafeSpot.UP + 1); y++) {
                    cubes.add(
                            world.getChunkStore().getChunkSectionReferenceAsync(x, y, z, GetChunkFlags.HIGH_PRIORITY));
                }
            }
        }
        return CompletableFuture.allOf(cubes.toArray(CompletableFuture[]::new))
                .thenApplyAsync(loaded -> rule.apply(new WorldBlocks(world), wanted), world);
    }

    private static int cube(double block) {
        return ChunkUtil.chunkCoordinate((int) Math.floor(block));
    }

    private static CompletableFuture<Optional<Spot>> nowhere() {
        return CompletableFuture.completedFuture(Optional.empty());
    }

    private static final class WorldBlocks implements SafeSpot.Blocks {

        private final SectionReader reader;

        WorldBlocks(World world) {
            reader = new SectionReader(world.getChunkStore());
        }

        @Override
        public boolean free(int x, int y, int z) {
            BlockType block = block(x, y, z);
            return reader.getFluidId(x, y, z) == Fluid.EMPTY_ID
                    && (block == null
                            || (block.getMaterial() == BlockMaterial.Empty && block.getDamageToEntities() == 0));
        }

        @Override
        public boolean solid(int x, int y, int z) {
            BlockType block = block(x, y, z);
            return block != null && block.getMaterial() == BlockMaterial.Solid && block.getDamageToEntities() == 0;
        }

        private BlockType block(int x, int y, int z) {
            int id = reader.getBlock(x, y, z);
            return id == BlockType.EMPTY_ID ? null : BlockType.getAssetMap().getAsset(id);
        }
    }
}
