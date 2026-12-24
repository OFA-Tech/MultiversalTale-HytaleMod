package net.ofatech.moontests;

import com.hypixel.hytale.assetstore.AssetLoadResult;
import com.hypixel.hytale.assetstore.AssetUpdateQuery;
import com.hypixel.hytale.assetstore.RawAsset;
import com.hypixel.hytale.assetstore.codec.ContainedAssetCodec;
import com.hypixel.hytale.builtin.fallingblocks.FallingBlock;
import com.hypixel.hytale.builtin.fallingblocks.FallingBlockTickingSystem;
import com.hypixel.hytale.builtin.weather.resources.WeatherResource;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.dependency.Dependency;
import com.hypixel.hytale.component.dependency.Order;
import com.hypixel.hytale.component.dependency.SystemDependency;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.math.vector.Transform;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.protocol.Color;
import com.hypixel.hytale.protocol.FlyMode;
import com.hypixel.hytale.protocol.SavedMovementStates;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.LoadAssetEvent;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.asset.type.gameplay.GameplayConfig;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.DefaultArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementConfig;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemPhysicsComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemPhysicsSystem;
import com.hypixel.hytale.server.core.modules.entity.item.ItemPrePhysicsSystem;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.modules.splitvelocity.VelocityConfig;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.system.PlayerVelocityInstructionSystem;
import com.hypixel.hytale.server.core.universe.world.SetBlockSettings;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.chunk.BlockOperations;
import com.hypixel.hytale.server.core.universe.world.spawn.GlobalSpawnProvider;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.FlatWorldGenProvider;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import com.hypixel.hytale.server.core.util.TargetUtil;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.joml.Vector3d;

/** Throwaway: answers the [test] questions of the places design. Never shipped. See PLAN.md. */
public final class MoonTests extends JavaPlugin {

    private static final String WORLD = "moontests_moon";
    private static final String RULES = "MoonTests_Moon";
    private static final double PULL = 32;
    /** Height of a player's feet on the flat ground. */
    private static final int GROUND = 64;
    private static final int MAX_HEIGHT = 100;
    // The same numbers PlaceRules gives for the Moon on Balanced.
    private static final double SPEED = Math.sqrt(9.80665 / 1.62);
    private static final double DAYS = Math.sqrt(29.53);
    private static final Transform SPAWN = new Transform(new Vector3d(0.5, 65, 0.5), new Rotation3f());

    /** Share of the normal pull that items and blocks keep in the test world. 1 is off. */
    private static volatile double itemPull = 1;
    /** Share of the normal pull that a player keeps while the push is on. */
    private static final Map<UUID, Double> PUSHED = new ConcurrentHashMap<>();

    private static final Map<UUID, Drift> DRIFTS = new ConcurrentHashMap<>();
    /** 20 blocks up: falling from here in the test world does not hurt. Away from the platform of "up". */
    private static final Transform FLOAT_START =
            new Transform(new Vector3d(30.5, GROUND + 20, 30.5), new Rotation3f());
    /** A push that air does not slow down, if 1 means "keep all of it". Hytale's own value is 0.96. */
    private static final VelocityConfig KEEP = new VelocityConfig();

    static {
        KEEP.setAirResistance(1);
        KEEP.setAirResistanceMax(1);
    }

    public MoonTests(JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        getEventRegistry().register(LoadAssetEvent.class, event -> loadRules());
        getEventRegistry().register(PlayerDisconnectEvent.class, event -> {
            PUSHED.remove(event.getPlayerRef().getUuid());
            DRIFTS.remove(event.getPlayerRef().getUuid());
        });
        getEntityStoreRegistry().registerSystem(new JumpMeter());
        getEntityStoreRegistry().registerSystem(new Drifting());
        getEntityStoreRegistry().registerSystem(new SlowItems());
        getEntityStoreRegistry().registerSystem(new SlowBlocks());
        getCommandRegistry().registerCommand(new TestCommand());
    }

    private void say(CommandContext context, String text) {
        context.sendMessage(Message.raw(text));
        log(text);
    }

    private void log(String text) {
        getLogger().at(Level.INFO).log("%s", text);
    }

    private static String format(String text, Object... values) {
        return String.format(Locale.ROOT, text, values);
    }

    // Test 1: world rules made from numbers when the server starts, on top of Hytale's own.

    private void loadRules() {
        MovementConfig normal = MovementConfig.getAssetMap().getAsset("Default");
        String movement = format(
                "{\"JumpForce\":%.4f,\"MinFallSpeedToEngageRoll\":%.4f,\"MaxFallSpeedToEngageRoll\":%.4f,"
                        + "\"MaxFallSpeedRollFullMitigation\":%.4f}",
                normal.getJumpForce() * SPEED,
                normal.getMinFallSpeedToEngageRoll() * SPEED,
                normal.getMaxFallSpeedToEngageRoll() * SPEED,
                normal.getMaxFallSpeedRollFullMitigation() * SPEED);
        report("movement", MovementConfig.getAssetStore()
                .loadBuffersWithKeys(getIdentifier().toString(), List.of(raw(movement)), AssetUpdateQuery.DEFAULT, false));

        var day = GameplayConfig.getAssetMap().getAsset("Default").getWorldConfig();
        int half = (int) Math.round((day.getDaytimeDurationSeconds() + day.getNighttimeDurationSeconds()) * DAYS / 2);
        String gameplay = format(
                "{\"World\":{\"DaytimeDurationSeconds\":%d,\"NighttimeDurationSeconds\":%d},"
                        + "\"Player\":{\"MovementConfig\":\"%s\"}}",
                half, half, RULES);
        report("gameplay", GameplayConfig.getAssetStore()
                .loadBuffersWithKeys(getIdentifier().toString(), List.of(raw(gameplay)), AssetUpdateQuery.DEFAULT, false));
    }

    private static RawAsset<String> raw(String json) {
        return new RawAsset<>(null, RULES, "Default", 0, json.toCharArray(), null, ContainedAssetCodec.Mode.NONE);
    }

    private void report(String what, AssetLoadResult<?, ?> result) {
        log("rules " + what + ": loaded " + result.getLoadedAssets().keySet() + ", failed "
                + result.getFailedToLoadKeys());
    }

    private static String rules(String id) {
        GameplayConfig rules = GameplayConfig.getAssetMap().getAsset(id);
        if (rules == null) {
            return id + ": MISSING";
        }
        MovementConfig move = MovementConfig.getAssetMap()
                .getAsset(rules.getPlayerConfig().getMovementConfigIndex());
        return format(
                "%s: jump %.2f, landing %.2f/%.2f/%.2f, base speed %.2f, day %d s, night %d s, hitbox %d",
                id,
                move.getJumpForce(),
                move.getMinFallSpeedToEngageRoll(),
                move.getMaxFallSpeedRollFullMitigation(),
                move.getMaxFallSpeedToEngageRoll(),
                move.getBaseSpeed(),
                rules.getWorldConfig().getDaytimeDurationSeconds(),
                rules.getWorldConfig().getNighttimeDurationSeconds(),
                rules.getPlayerConfig().getHitboxCollisionConfigIndex());
    }

    private final class TestCommand extends AbstractPlayerCommand {

        private final RequiredArg<String> test = withRequiredArg(
                "test", "go, back, up, barrel, rules, show, mass, drag, push, float, thrust, pull, drift, reset, items, sky, time, dead",
                ArgTypes.STRING);
        private final DefaultArg<Double> value = withDefaultArg("value", "number", ArgTypes.DOUBLE, 1.0, "1");

        private TestCommand() {
            super("moontest", "Throwaway Moon tests");
            requirePermission("moontests.use");
        }

        @Override
        protected void execute(
                CommandContext context, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world) {
            double number = context.get(value);
            MovementManager movement = store.getComponent(ref, MovementManager.getComponentType());
            switch (context.get(test)) {
                case "go" -> moon().whenComplete((moon, error) -> world.execute(() -> {
                    if (error != null) {
                        say(context, "the test world failed: " + error);
                    } else {
                        teleport(context, ref, moon, SPAWN);
                    }
                }));
                case "back" -> {
                    World main = Universe.get().getDefaultWorld();
                    main.getWorldConfig()
                            .getSpawnProvider()
                            .getSpawnPointAsync(main, player.getUuid())
                            .thenAccept(spawn -> world.execute(() -> teleport(context, ref, main, spawn)));
                }
                case "up" -> up(context, ref, world, (int) Math.round(number));
                case "barrel" -> barrel(context, store, world);
                case "rules" -> {
                    say(context, rules("Default"));
                    say(context, rules(RULES));
                }
                case "show" -> {
                    var now = movement.getSettings();
                    say(context, format(
                            "%s: jump %.2f, mass %.3f, drag %.3f, landing %.2f, push %s, items %.3f, fly %s, "
                                    + "flying %s, air drag %.3f, floating %s",
                            world.getName(), now.jumpForce, now.mass, now.dragCoefficient,
                            now.minFallSpeedToEngageRoll, PUSHED.get(player.getUuid()), itemPull, now.fly,
                            store.getComponent(ref, MovementStatesComponent.getComponentType())
                                    .getMovementStates().flying,
                            now.airDragMin, DRIFTS.containsKey(player.getUuid())));
                }
                case "mass" -> {
                    movement.getSettings().mass = (float) (movement.getDefaultSettings().mass * number);
                    movement.update(player.getPacketHandler());
                    say(context, "mass " + movement.getSettings().mass);
                }
                case "drag" -> {
                    movement.getSettings().dragCoefficient =
                            (float) (movement.getDefaultSettings().dragCoefficient * number);
                    movement.update(player.getPacketHandler());
                    say(context, "drag " + movement.getSettings().dragCoefficient);
                }
                case "push" -> {
                    PUSHED.put(player.getUuid(), number);
                    say(context, "push: you should keep " + number + " of the pull");
                }
                case "float" -> startFloating(context, ref, player, world, movement, (int) number);
                case "thrust" -> {
                    Drift drift = DRIFTS.get(player.getUuid());
                    if (drift == null) {
                        say(context, "float first");
                        return;
                    }
                    Vector3d push = TargetUtil.getLook(ref, store).getDirection().mul(number);
                    if (drift.way == 3) {
                        drift.speed.add(push);
                    } else {
                        store.getComponent(ref, Velocity.getComponentType())
                                .addInstruction(push, KEEP, ChangeVelocityType.Add);
                    }
                    say(context, format("pushed %.2f, %.2f, %.2f", push.x, push.y, push.z));
                }
                case "pull" -> {
                    Drift drift = DRIFTS.get(player.getUuid());
                    if (drift == null) {
                        say(context, "float first");
                        return;
                    }
                    var look = TargetUtil.getLook(ref, store);
                    drift.pull = number;
                    drift.pullTo = look.getDirection()
                            .mul(30)
                            .add(store.getComponent(ref, TransformComponent.getComponentType()).getPosition());
                    say(context, "pull " + number + " toward a point 30 blocks ahead");
                }
                case "drift" -> {
                    Drift drift = DRIFTS.get(player.getUuid());
                    if (drift == null) {
                        say(context, "float first");
                        return;
                    }
                    drift.measure(store.getComponent(ref, TransformComponent.getComponentType()).getPosition(), number);
                    say(context, "measuring for " + number + " s, hands off the keys");
                }
                case "reset" -> {
                    PUSHED.remove(player.getUuid());
                    DRIFTS.remove(player.getUuid());
                    movement.resetDefaultsAndUpdate(ref, store);
                    Player.applyMovementStates(
                            ref,
                            new SavedMovementStates(false),
                            store.getComponent(ref, MovementStatesComponent.getComponentType()).getMovementStates(),
                            store);
                    say(context, "movement is back to this world's rules");
                }
                case "items" -> {
                    itemPull = number;
                    say(context, "items and blocks in the test world keep " + number + " of the pull");
                }
                case "sky" -> {
                    String sky = number == 1 ? "MoonTests_Sky_Clear" : "MoonTests_Sky_Black";
                    store.getResource(WeatherResource.getResourceType()).setForcedWeather(sky);
                    say(context, sky);
                }
                case "time" -> {
                    WorldTimeResource time = store.getResource(WorldTimeResource.getResourceType());
                    if (number < 1) {
                        time.setDayTime(number, world, store);
                    }
                    say(context, format("game time %s, day progress %.4f", time.getGameTime(), time.getDayProgress()));
                }
                case "dead" -> deadWorld(context, store, ref, player, world);
                default -> say(context, "unknown test");
            }
        }
    }

    private static CompletableFuture<World> moon() {
        World moon = Universe.get().getWorld(WORLD);
        return moon != null ? CompletableFuture.completedFuture(moon) : make(WORLD, RULES);
    }

    private static CompletableFuture<World> make(String name, String rules) {
        WorldConfig config = new WorldConfig();
        config.setGameplayConfig(rules);
        config.setForcedWeather("MoonTests_Sky_Clear");
        config.setSpawningNPC(false);
        config.setSpawnProvider(new GlobalSpawnProvider(SPAWN));
        config.setWorldGenProvider(new FlatWorldGenProvider(
                new Color((byte) 128, (byte) 128, (byte) 128),
                new FlatWorldGenProvider.Layer[] {
                    new FlatWorldGenProvider.Layer(0, 64, "Env_Default_Void", "Rock_Basalt")
                }));
        return Universe.get().makeWorld(name, Universe.get().getWorldsPath().resolve(name), config);
    }

    private CompletableFuture<Void> teleport(CommandContext context, Ref<EntityStore> ref, World to, Transform where) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Teleport teleport = Teleport.createForPlayer(to, where);
        teleport.setOnComplete(done);
        ref.getStore().addComponent(ref, Teleport.getComponentType(), teleport);
        return done.whenComplete((ok, error) ->
                say(context, "teleport to " + to.getName() + ": " + (error == null ? "arrived" : "FAILED " + error)));
    }

    // Tests 3 and 5: a 3x3 platform to walk or drop things off. Clears the last one, so nothing is hit on the way down.

    private void up(CommandContext context, Ref<EntityStore> ref, World world, int height) {
        if (!WORLD.equals(world.getName()) || height < 1 || height > MAX_HEIGHT) {
            say(context, "up works in the test world only, from 1 to " + MAX_HEIGHT + " blocks");
            return;
        }
        int basalt = BlockType.getAssetMap().getIndex("Rock_Basalt");
        for (int y = GROUND; y < GROUND + MAX_HEIGHT; y++) {
            boolean floor = y == GROUND + height - 1;
            int id = floor ? basalt : BlockType.EMPTY_ID;
            BlockType type = floor ? BlockType.getAssetMap().getAsset(basalt) : BlockType.EMPTY;
            for (int x = 8; x <= 10; x++) {
                for (int z = 8; z <= 10; z++) {
                    var section = world.getChunkStore().getChunkSectionReferenceAtBlock(x, y, z);
                    if (section == null || !section.isValid()) {
                        say(context, "the platform's place is not loaded, walk to 9, 9 and try again");
                        return;
                    }
                    BlockOperations.setBlock(
                            world.getChunkStore(), section, x, y, z, id, type,
                            RotationTuple.NONE_INDEX, FillerBlockUtil.NO_FILLER, SetBlockSettings.NONE);
                }
            }
        }
        teleport(context, ref, world, new Transform(new Vector3d(9.5, GROUND + height, 9.5), new Rotation3f()));
    }

    private void barrel(CommandContext context, Store<EntityStore> store, World world) {
        if (!WORLD.equals(world.getName())) {
            say(context, "barrel works in the test world only");
            return;
        }
        BlockType type = BlockType.getAssetMap().getAsset("Debug_Falling_Barrel");
        var barrel = type == null ? null : FallingBlock.generateFallingBlock(
                type, new Vector3d(13.5, GROUND + 10.5, 9.5), RotationTuple.NONE, type.getFallingBlockSettings());
        if (barrel == null) {
            say(context, "Hytale did not make the barrel");
            return;
        }
        store.addEntity(barrel, AddReason.SPAWN);
        say(context, "barrel falling from 10 blocks at 13, 9");
    }

    // Test 8: a teleport to a world that has already closed. The player has left the old world by then.

    private void deadWorld(
            CommandContext context, Store<EntityStore> store, Ref<EntityStore> ref, PlayerRef player, World world) {
        Transform home = new Transform(
                new Vector3d(store.getComponent(ref, TransformComponent.getComponentType()).getPosition()),
                new Rotation3f());
        make("moontests_dead", "Default")
                .thenCompose(dead -> Universe.get().removeWorldAsync(dead.getName()).thenApply(removed -> dead))
                .whenComplete((dead, error) -> world.execute(() -> {
                    if (error != null) {
                        say(context, "could not prepare the closed world: " + error);
                        return;
                    }
                    teleport(context, ref, dead, SPAWN).exceptionally(failure -> {
                        log("in no world: " + (player.getReference() == null) + ", still connected: "
                                + player.getPacketHandler().stillActive() + ". Trying to bring them back in 20 s");
                        CompletableFuture.delayedExecutor(20, TimeUnit.SECONDS).execute(() -> bringBack(player, world, home));
                        return null;
                    });
                }));
    }

    private void bringBack(PlayerRef player, World world, Transform home) {
        try {
            CompletableFuture<PlayerRef> back = world.addPlayer(player, home);
            if (back == null) {
                log("bring back: the player had already disconnected");
                return;
            }
            back.whenComplete((ok, error) -> log("bring back: " + (error == null ? "worked" : "FAILED " + error)));
        } catch (RuntimeException e) {
            log("bring back: FAILED " + e);
        }
    }

    /** Measures every jump and fall in every world, so normal ones can be compared. Also applies the push. */
    private final class JumpMeter extends EntityTickingSystem<EntityStore> {

        private static final class Flight {
            long start;
            long top;
            long landed;
            double startY;
            double topY;
            double landY;
            double speed;
            float health;
            boolean rolled;
        }

        private final Map<UUID, Flight> flights = new ConcurrentHashMap<>();

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(
                    PlayerRef.getComponentType(),
                    MovementStatesComponent.getComponentType(),
                    TransformComponent.getComponentType(),
                    Velocity.getComponentType(),
                    EntityStatMap.getComponentType());
        }

        @Override
        public void tick(
                float dt, int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            var states = chunk.getComponent(index, MovementStatesComponent.getComponentType()).getMovementStates();
            Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
            double y = chunk.getComponent(index, TransformComponent.getComponentType()).getPosition().y();
            float health = chunk.getComponent(index, EntityStatMap.getComponentType())
                    .get(DefaultEntityStatTypes.getHealth())
                    .get();
            UUID id = player.getUuid();
            long now = System.nanoTime();

            Double kept = PUSHED.get(id);
            if (kept != null && !states.onGround && !states.flying) {
                velocity.addInstruction(new Vector3d(0, PULL * (1 - kept) * dt, 0), null, ChangeVelocityType.Add);
            }

            Flight flight = flights.get(id);
            if (flight == null) {
                if (!states.onGround && !states.flying) {
                    flight = new Flight();
                    flight.start = flight.top = now;
                    flight.startY = flight.topY = y;
                    flight.health = health;
                    flights.put(id, flight);
                }
                return;
            }
            flight.rolled |= states.rolling;
            if (flight.landed == 0) {
                if (y > flight.topY) {
                    flight.topY = y;
                    flight.top = now;
                }
                flight.speed = Math.max(flight.speed, -velocity.getClientVelocity().y());
                if (states.onGround || states.flying) {
                    flight.landed = now;
                    flight.landY = y;
                }
                return;
            }
            // Half a second later, so the damage of the landing is in the health.
            if (now - flight.landed < 500_000_000L) {
                return;
            }
            flights.remove(id);
            double height = flight.topY - flight.landY;
            if (height < 0.5) {
                return;
            }
            double down = (flight.landed - flight.top) / 1e9;
            String text = format(
                    "%s: up %.2f blocks in %.2f s, down %.2f blocks in %.2f s (%.2f times normal), landed at %.1f, health %.1f -> %.1f, rolled: %s",
                    store.getExternalData().getWorld().getName(),
                    flight.topY - flight.startY, (flight.top - flight.start) / 1e9,
                    height, down, down / Math.sqrt(2 * height / PULL), flight.speed, flight.health, health, flight.rolled);
            player.sendMessage(Message.raw(text));
            log(text);
        }
    }

    // Test 9: floating without a pull, in three ways. 1: cancel the pull every tick. 2: forced flight at speed 0.
    // 3: the server keeps the speed and sends all of it every tick.

    private void startFloating(
            CommandContext context, Ref<EntityStore> ref, PlayerRef player, World world, MovementManager movement, int way) {
        if (!WORLD.equals(world.getName()) || way < 1 || way > 3) {
            say(context, "float works in the test world only, with 1, 2 or 3");
            return;
        }
        movement.applyDefaultSettings();
        var settings = movement.getSettings();
        settings.airDragMin = settings.airDragMax = 1;
        settings.airFrictionMin = settings.airFrictionMax = 0;
        settings.airControlMinMultiplier = settings.airControlMaxMultiplier = 0;
        settings.variableJumpFallForce = 0;
        if (way == 2) {
            settings.fly = FlyMode.Forced;
            settings.horizontalFlySpeed = settings.verticalFlySpeed = 0;
        }
        movement.update(player.getPacketHandler());
        PUSHED.remove(player.getUuid());
        DRIFTS.put(player.getUuid(), new Drift(way));
        teleport(context, ref, world, FLOAT_START);
    }

    private static final class Drift {
        final int way;
        /** Way 3 only: the speed the server keeps for the player. */
        final Vector3d speed = new Vector3d();
        double pull;
        Vector3d pullTo;

        double seconds;
        long started;
        long sampled;
        Vector3d start;
        Vector3d last;
        Vector3d line;
        double first;
        double slowest;
        double fastest;
        double sideways;

        Drift(int way) {
            this.way = way;
        }

        void measure(Vector3d from, double howLong) {
            seconds = howLong;
            started = sampled = System.nanoTime();
            start = new Vector3d(from);
            last = new Vector3d(from);
            line = null;
            slowest = Double.MAX_VALUE;
            fastest = sideways = 0;
        }

        /** One sample a second. Returns the result once the time is up. */
        String sample(Vector3d now) {
            long time = System.nanoTime();
            if (start == null || time - sampled < 1_000_000_000L) {
                return null;
            }
            Vector3d step = new Vector3d(now).sub(last);
            double speed = step.length() / ((time - sampled) / 1e9);
            if (line == null) {
                first = speed;
                line = speed < 0.05 ? new Vector3d() : new Vector3d(step).normalize();
            }
            slowest = Math.min(slowest, speed);
            fastest = Math.max(fastest, speed);
            Vector3d moved = new Vector3d(now).sub(start);
            sideways = Math.max(sideways, new Vector3d(line).mul(-moved.dot(line)).add(moved).length());
            last = new Vector3d(now);
            sampled = time;
            if (time - started < seconds * 1e9) {
                return null;
            }
            String result = format(
                    "way %d, %.0f s: moved %.2f blocks (%.2f up), speed first %.3f, last %.3f, slowest %.3f, "
                            + "fastest %.3f, off the line %.2f",
                    way, (time - started) / 1e9, moved.length(), moved.y, first, speed, slowest, fastest, sideways);
            start = null;
            return result;
        }
    }

    private final class Drifting extends EntityTickingSystem<EntityStore> {

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(
                    PlayerRef.getComponentType(),
                    MovementStatesComponent.getComponentType(),
                    TransformComponent.getComponentType(),
                    Velocity.getComponentType());
        }

        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.BEFORE, PlayerVelocityInstructionSystem.class));
        }

        @Override
        public void tick(
                float dt, int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
            PlayerRef player = chunk.getComponent(index, PlayerRef.getComponentType());
            Drift drift = DRIFTS.get(player.getUuid());
            if (drift == null) {
                return;
            }
            if (!WORLD.equals(store.getExternalData().getWorld().getName())) {
                DRIFTS.remove(player.getUuid());
                return;
            }
            Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
            Vector3d position = chunk.getComponent(index, TransformComponent.getComponentType()).getPosition();

            Vector3d change = new Vector3d();
            if (drift.pull != 0) {
                Vector3d toPoint = new Vector3d(drift.pullTo).sub(position);
                if (toPoint.length() < 2) {
                    drift.pull = 0;
                    say(player, "reached the point, the pull is off");
                } else {
                    change.add(toPoint.normalize().mul(drift.pull * dt));
                }
            }
            if (drift.way == 3) {
                drift.speed.add(change);
                velocity.addInstruction(new Vector3d(drift.speed), KEEP, ChangeVelocityType.Set);
            } else {
                var states = chunk.getComponent(index, MovementStatesComponent.getComponentType()).getMovementStates();
                if (drift.way == 1 && !states.onGround) {
                    velocity.addInstruction(new Vector3d(0, PULL * dt, 0), null, ChangeVelocityType.Add);
                }
                if (change.lengthSquared() > 0) {
                    velocity.addInstruction(change, KEEP, ChangeVelocityType.Add);
                }
            }

            String result = drift.sample(position);
            if (result != null) {
                say(player, result);
            }
        }

        private void say(PlayerRef player, String text) {
            player.sendMessage(Message.raw(text));
            log(text);
        }
    }

    // Test 5: give back part of the pull after Hytale has applied it and before it moves the item or block.

    private static void giveBack(float dt, Velocity velocity, Store<EntityStore> store) {
        if (itemPull < 1 && WORLD.equals(store.getExternalData().getWorld().getName()) && velocity.getY() < 0) {
            velocity.setY(Math.min(0, velocity.getY() + PULL * (1 - itemPull) * dt));
        }
    }

    private void logFall(String what, int index, ArchetypeChunk<EntityStore> chunk, Velocity velocity) {
        if (velocity.getY() < -0.5) {
            log(format(
                    "%s %s y %.3f speed %.3f at %d ms",
                    what, chunk.getReferenceTo(index),
                    chunk.getComponent(index, TransformComponent.getComponentType()).getPosition().y(),
                    velocity.getY(), System.nanoTime() / 1_000_000));
        }
    }

    private final class SlowItems extends EntityTickingSystem<EntityStore> {

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(
                    ItemPhysicsComponent.getComponentType(),
                    TransformComponent.getComponentType(),
                    Velocity.getComponentType());
        }

        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(
                    new SystemDependency<>(Order.AFTER, ItemPrePhysicsSystem.class),
                    new SystemDependency<>(Order.BEFORE, ItemPhysicsSystem.class));
        }

        @Override
        public void tick(
                float dt, int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
            Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
            giveBack(dt, velocity, store);
            logFall("item", index, chunk, velocity);
        }
    }

    private final class SlowBlocks extends EntityTickingSystem<EntityStore> {

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(
                    FallingBlock.getComponentType(),
                    TransformComponent.getComponentType(),
                    Velocity.getComponentType());
        }

        @Override
        public Set<Dependency<EntityStore>> getDependencies() {
            return Set.of(new SystemDependency<>(Order.AFTER, FallingBlockTickingSystem.class));
        }

        @Override
        public void tick(
                float dt, int index, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store, CommandBuffer<EntityStore> commands) {
            Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
            giveBack(dt, velocity, store);
            logFall("block", index, chunk, velocity);
        }
    }
}
