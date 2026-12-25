package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.builtin.weather.resources.WeatherResource;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.infrastructure.platforms.hytale.mapping.Ids;

public final class HytaleSkyWorlds implements SkyWorlds {

    private final Log log;
    private final Failures failures = new Failures();

    public HytaleSkyWorlds(Log log) {
        this.log = log;
    }

    @Override
    public Optional<String> main() {
        return Optional.ofNullable(Universe.get().getDefaultWorld()).map(World::getName);
    }

    @Override
    public long seed() {
        World main = Universe.get().getDefaultWorld();
        return main == null ? 0 : main.getWorldConfig().getSeed();
    }

    @Override
    public Collection<PlayerId> players(String name) {
        World world = Universe.get().getWorld(name);
        // Read from any thread: Hytale 0.8.3 keeps a world's players in a ConcurrentHashMap.
        return world == null
                ? List.of()
                : world.getPlayerRefs().stream()
                        .map(player -> Ids.player(player).id())
                        .toList();
    }

    @Override
    public Collection<String> all() {
        return List.copyOf(Universe.get().getWorlds().keySet());
    }

    @Override
    public long opening(String name) {
        return System.identityHashCode(Universe.get().getWorld(name));
    }

    @Override
    public boolean weather(String name, Consumer<SkyWorlds.Weather> work) {
        World world = Universe.get().getWorld(name);
        if (world == null || !world.isAlive()) {
            return false;
        }
        // Kept apart by the work's class: a look that works does not make a failing change news again.
        String what = name + " " + work.getClass().getName();
        // A closing world refuses new work, and a fault of the work shows on its thread.
        try {
            world.execute(() -> {
                try {
                    // A world is listed before its store is there.
                    if (world.getEntityStore().getStore() == null) {
                        return;
                    }
                    work.accept(new Forced(world));
                    failures.worked(what);
                } catch (Throwable e) {
                    failed(what, name, e);
                }
            });
            return true;
        } catch (Throwable e) {
            failed(what, name, e);
            return false;
        }
    }

    @Override
    public void run(String name, Runnable work) {
        World world = Universe.get().getWorld(name);
        if (world == null || !world.isAlive()) {
            return;
        }
        String what = name + " run";
        try {
            world.execute(() -> {
                try {
                    if (world.getEntityStore().getStore() != null) {
                        work.run();
                        failures.worked(what);
                    }
                } catch (Throwable e) {
                    failed(what, name, e);
                }
            });
        } catch (Throwable e) {
            failed(what, name, e);
        }
    }

    private void failed(String what, String name, Throwable e) {
        failures.report(log, what, "The weather of " + name + " could not be read or set", e);
    }

    private record Forced(World world) implements SkyWorlds.Weather {

        @Override
        public Optional<String> forced() {
            int index = resource().getForcedWeatherIndex();
            return index == com.hypixel.hytale.server.core.asset.type.weather.config.Weather.UNKNOWN_ID
                    ? Optional.empty()
                    : Optional.ofNullable(com.hypixel.hytale.server.core.asset.type.weather.config.Weather.getAssetMap()
                                    .getAsset(index))
                            .map(com.hypixel.hytale.server.core.asset.type.weather.config.Weather::getId);
        }

        @Override
        public Optional<String> configured() {
            return Optional.ofNullable(world.getWorldConfig().getForcedWeather());
        }

        @Override
        public boolean exists(String id) {
            return com.hypixel.hytale.server.core.asset.type.weather.config.Weather.getAssetMap()
                            .getAsset(id)
                    != null;
        }

        @Override
        public void force(Optional<String> id) {
            resource().setForcedWeather(id.orElse(null));
        }

        private WeatherResource resource() {
            return world.getEntityStore().getStore().getResource(WeatherResource.getResourceType());
        }
    }
}
