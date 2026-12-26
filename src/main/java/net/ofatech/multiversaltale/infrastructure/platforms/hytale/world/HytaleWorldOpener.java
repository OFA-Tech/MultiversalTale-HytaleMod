package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.builtin.hytalegenerator.assets.biomes.BiomeAsset;
import com.hypixel.hytale.builtin.hytalegenerator.assets.worldstructures.WorldStructureAsset;
import com.hypixel.hytale.builtin.hytalegenerator.plugin.HandleProvider;
import com.hypixel.hytale.builtin.hytalegenerator.plugin.HytaleGenerator;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.common.plugin.PluginIdentifier;
import com.hypixel.hytale.common.semver.SemverRange;
import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.server.core.asset.type.weather.config.Weather;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.events.AddWorldEvent;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.IWorldGenProvider;
import com.hypixel.hytale.server.core.universe.world.worldgen.provider.VoidWorldGenProvider;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.WorldGate;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.WorldIds;
import net.ofatech.multiversaltale.domain.ports.place.WorldOpener;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.infrastructure.persistence.OwnerFiles;
import org.bson.BsonArray;
import org.bson.BsonDocument;
import org.bson.BsonString;

/** Our worlds list this mod as required, which also tells them apart from any other world of the same name. */
public final class HytaleWorldOpener implements WorldOpener, OwnWorlds, WorldIds {

    private static final String NOT_OURS = "it was not made by this mod, or its settings file is missing or damaged";

    /** Our own places. Those of other mods are known by the file in their world's folder. */
    private static final String OUR_WORLDS = "multiversaltale_";

    private final PluginIdentifier mod;
    private final OwnerFiles owners;
    private final Log log;

    public HytaleWorldOpener(PluginIdentifier mod, OwnerFiles owners, Log log) {
        this.mod = mod;
        this.owners = owners;
        this.log = log;
    }

    /**
     * At start Hytale would open a world with missing or damaged settings as a new, ordinary one, and fill a world whose
     * terrain or biome file is missing with other ground. This event comes before anything is written, and after those
     * files are loaded.
     */
    public void keepBrokenWorldsClosed(EventRegistry events) {
        events.registerGlobal(AddWorldEvent.class, (AddWorldEvent event) -> {
            World world = event.getWorld();
            WorldConfig config = world.getWorldConfig();
            Optional<String> found = WorldGate.closed(
                    world.getName().startsWith(OUR_WORLDS),
                    OwnerFiles.isIn(world.getSavePath()),
                    listsUs(config),
                    owners.isDisputed(world.getName()),
                    () -> problemWith(config));
            found.ifPresent(problem -> {
                event.setCancelled(true);
                log.warn("Kept the world " + world.getName() + " closed: " + problem);
            });
        });
    }

    @Override
    public CompletableFuture<Void> open(PlaceSheet place) {
        terrainProblem(place.terrain()).ifPresent(problem -> check(false, problem));

        Universe universe = Universe.get();
        String name = place.worldName();
        World loaded = universe.getWorld(name);
        if (loaded != null) {
            checkUsable(loaded.getWorldConfig(), name);
            check(loaded.isAlive(), "the world " + name + " is stopping");
            return CompletableFuture.completedFuture(null);
        }

        Path folder = universe.validateWorldPath(name);
        // A folder with only our file is a world that was never finished.
        if (!owners.holdsWorld(name)) {
            return universe.makeWorld(name, folder, newWorld(place)).thenAccept(world -> {});
        }
        check(universe.isWorldLoadable(name), "the folder of the world " + name + " has no settings file");
        return universe.getWorldConfigProvider()
                .load(folder, name)
                .thenCompose(config -> {
                    checkUsable(config, name);
                    return universe.makeWorld(name, folder, config);
                })
                .thenAccept(world -> {});
    }

    @Override
    public boolean loaded(PlaceSheet place) {
        World world = Universe.get().getWorld(place.worldName());
        return world != null && world.isAlive();
    }

    @Override
    public boolean made(String name) {
        World world = Universe.get().getWorld(name);
        return world != null && ours(world.getWorldConfig());
    }

    @Override
    public String id(String name) {
        return Universe.get().getWorld(name).getWorldConfig().getUuid().toString();
    }

    /**
     * shortcut: a world made again and closed since counts as the old one until it opens. Hytale opens all saved worlds at
     * start, so read the id from the closed world's file only if that ever changes.
     */
    @Override
    public boolean gone(String name, String id) {
        Universe universe = Universe.get();
        return universe.getWorld(name) == null ? !universe.isWorldLoadable(name) : !id(name).equals(id);
    }

    private WorldConfig newWorld(PlaceSheet place) {
        WorldConfig config = new WorldConfig();
        config.setWorldGenProvider(generator(place.terrain()));
        config.setRequiredPlugins(Map.of(mod, SemverRange.WILDCARD));
        config.setSpawningNPC(false);
        // A saved world that names a missing file no longer loads after a restart.
        if (weatherExists(place.weather())) {
            config.setForcedWeather(place.weather());
        }
        return config;
    }

    private static IWorldGenProvider generator(String terrain) {
        if (terrain.equals(PlaceSheet.NO_TERRAIN)) {
            return new VoidWorldGenProvider();
        }
        HandleProvider generator = (HandleProvider)
                IWorldGenProvider.CODEC.getCodecFor(HandleProvider.ID).getDefaultValue();
        generator.setWorldStructureName(terrain);
        return generator;
    }

    @Override
    public List<String> missingFiles(PlaceSheet place) {
        return WorldGate.missingFiles(
                place, HytaleWorldOpener::weatherExists, HytaleWorldOpener::biomesOf, HytaleWorldOpener::biomeExists);
    }

    private static Optional<String> terrainProblem(String terrain) {
        return WorldGate.terrainProblem(terrain, HytaleWorldOpener::biomesOf, HytaleWorldOpener::biomeExists);
    }

    private static boolean weatherExists(String weather) {
        return Weather.getAssetMap().getAsset(weather) != null;
    }

    private static boolean biomeExists(String biome) {
        return BiomeAsset.getAssetStore().getAssetMap().getAsset(biome) != null;
    }

    private static Optional<List<String>> biomesOf(String terrain) {
        HytaleGenerator generator = HytaleGenerator.get();
        WorldStructureAsset file = generator == null || generator.getAssetManager() == null
                ? null
                : generator.getAssetManager().getWorldStructureAsset(terrain);
        return Optional.ofNullable(file).map(HytaleWorldOpener::biomes);
    }

    /** Hytale has no getter for these, so they are read from the file as Hytale would save it. */
    private static List<String> biomes(WorldStructureAsset file) {
        BsonDocument saved =
                WorldStructureAsset.CODEC.encode(file, new ExtraInfo()).asDocument();
        List<String> names = new ArrayList<>();
        if (saved.get("DefaultBiome") instanceof BsonString name) {
            names.add(name.getValue());
        }
        if (saved.get("Biomes") instanceof BsonArray ranges) {
            ranges.forEach(
                    range -> names.add(range.asDocument().getString("Biome").getValue()));
        }
        return names;
    }

    private void checkUsable(WorldConfig config, String name) {
        problemWith(config).ifPresent(problem -> check(false, "the world " + name + " stays closed: " + problem));
    }

    /** A check that fails is a problem too: an error in the listener would let Hytale open the world. */
    private Optional<String> problemWith(WorldConfig config) {
        try {
            if (!ours(config)) {
                return Optional.of(NOT_OURS);
            }
            return config.getWorldGenProvider() instanceof HandleProvider saved
                    ? terrainProblem(saved.getWorldStructureName())
                    : Optional.empty();
        } catch (RuntimeException | LinkageError e) {
            return Optional.of("it could not be checked: " + e);
        }
    }

    /** An error in the listener would let Hytale open the world. */
    private boolean listsUs(WorldConfig config) {
        try {
            return ours(config);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Hytale reads settings it cannot open as those of a new, ordinary world, which does not list this mod. */
    private boolean ours(WorldConfig config) {
        Map<PluginIdentifier, SemverRange> required = config.getRequiredPlugins();
        return required != null && required.containsKey(mod);
    }

    private static void check(boolean fine, String problem) {
        if (!fine) {
            throw new IllegalStateException(problem);
        }
    }
}
