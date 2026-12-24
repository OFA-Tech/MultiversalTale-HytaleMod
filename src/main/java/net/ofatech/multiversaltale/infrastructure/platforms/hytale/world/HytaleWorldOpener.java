package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.builtin.hytalegenerator.plugin.HandleProvider;
import com.hypixel.hytale.builtin.hytalegenerator.plugin.HytaleGenerator;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.ports.place.WorldOpener;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Our worlds list this mod as required, which also tells them apart from any other world of the same name. */
public final class HytaleWorldOpener implements WorldOpener {

    private static final String NO_TERRAIN = "none";

    private static final String NOT_OURS = "it was not made by this mod, or its settings file is missing or damaged";

    /** shortcut: every place is ours for now, ask the place sheets once addons can add places. */
    private static final String OUR_WORLDS = "multiversaltale_";

    private final PluginIdentifier mod;
    private final Log log;

    public HytaleWorldOpener(PluginIdentifier mod, Log log) {
        this.mod = mod;
        this.log = log;
    }

    /**
     * At start Hytale would open a world with missing or damaged settings as a new, ordinary one, and fill a world whose
     * terrain file is missing with its own ground. This event comes before anything is written, and after the terrain
     * files are loaded.
     */
    public void keepBrokenWorldsClosed(EventRegistry events) {
        events.registerGlobal(AddWorldEvent.class, (AddWorldEvent event) -> {
            World world = event.getWorld();
            if (!world.getName().startsWith(OUR_WORLDS)) {
                return;
            }
            problemWith(world.getWorldConfig()).ifPresent(problem -> {
                event.setCancelled(true);
                log.warn("Kept the world " + world.getName() + " closed: " + problem);
            });
        });
    }

    @Override
    public CompletableFuture<Void> open(PlaceSheet place) {
        check(place.terrain().equals(NO_TERRAIN) || terrainExists(place.terrain()), noTerrain(place.terrain()));

        Universe universe = Universe.get();
        String name = place.worldName();
        World loaded = universe.getWorld(name);
        if (loaded != null) {
            checkUsable(loaded.getWorldConfig(), name);
            check(loaded.isAlive(), "the world " + name + " is stopping");
            return CompletableFuture.completedFuture(null);
        }

        Path folder = universe.validateWorldPath(name);
        if (Files.notExists(folder)) {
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

    private WorldConfig newWorld(PlaceSheet place) {
        WorldConfig config = new WorldConfig();
        config.setWorldGenProvider(generator(place.terrain()));
        config.setRequiredPlugins(Map.of(mod, SemverRange.WILDCARD));
        config.setSpawningNPC(false);
        // A saved world that names a missing file no longer loads after a restart.
        if (Weather.getAssetMap().getAsset(place.weather()) != null) {
            config.setForcedWeather(place.weather());
        }
        return config;
    }

    private static IWorldGenProvider generator(String terrain) {
        if (terrain.equals(NO_TERRAIN)) {
            return new VoidWorldGenProvider();
        }
        HandleProvider generator = (HandleProvider)
                IWorldGenProvider.CODEC.getCodecFor(HandleProvider.ID).getDefaultValue();
        generator.setWorldStructureName(terrain);
        return generator;
    }

    private static boolean terrainExists(String terrain) {
        HytaleGenerator generator = HytaleGenerator.get();
        return generator != null
                && generator.getAssetManager() != null
                && generator.getAssetManager().getWorldStructureAsset(terrain) != null;
    }

    private void checkUsable(WorldConfig config, String name) {
        problemWith(config).ifPresent(problem -> check(false, "the world " + name + " stays closed: " + problem));
    }

    private Optional<String> problemWith(WorldConfig config) {
        if (!ours(config)) {
            return Optional.of(NOT_OURS);
        }
        if (config.getWorldGenProvider() instanceof HandleProvider saved
                && !terrainExists(saved.getWorldStructureName())) {
            return Optional.of(noTerrain(saved.getWorldStructureName()));
        }
        return Optional.empty();
    }

    private static String noTerrain(String terrain) {
        return "there is no terrain file " + terrain;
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
