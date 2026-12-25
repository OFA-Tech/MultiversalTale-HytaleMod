package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.modules.time.TimeResource;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalDouble;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.ports.place.WorldClocks;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import org.bson.BsonDocument;
import org.bson.BsonInt32;

/** Not seen in game. */
public final class HytaleWorldClocks implements WorldClocks {

    private final Log log;
    private final Failures failures = new Failures();

    public HytaleWorldClocks(Log log) {
        this.log = log;
    }

    @Override
    public Optional<LocalDateTime> mainTime() {
        return time(Universe.get().getDefaultWorld());
    }

    @Override
    public boolean sunUp(LocalDateTime time) {
        try {
            // Hytale's own sum, on a clock of our own, so it asks no world and is safe on any thread.
            var sky = new WorldTimeResource();
            sky.setGameTime0(time.toInstant(WorldTimeResource.ZONE_OFFSET));
            return sky.getSunlightFactor() > 0;
        } catch (Throwable e) {
            if (failures.news("sunlight", e)) {
                log.error("Hytale's sunlight cannot be read, so day is its sun's time, 4:48 to 19:12", e);
            }
            int since = time.toLocalTime().toSecondOfDay() - WorldTimeResource.SUNRISE_SECONDS;
            return since >= 0 && since < WorldTimeResource.DAYTIME_SECONDS;
        }
    }

    @Override
    public double mainDaySeconds() {
        World main = Universe.get().getDefaultWorld();
        return main == null
                ? com.hypixel.hytale.server.core.asset.type.gameplay.WorldConfig.DEFAULT_TOTAL_DAY_DURATION_SECONDS
                : (double) main.getDaytimeDurationSeconds() + main.getNighttimeDurationSeconds();
    }

    @Override
    public double mainSpeed() {
        World main = Universe.get().getDefaultWorld();
        Optional<LocalDateTime> now = time(main);
        if (now.isEmpty()) {
            return WorldTimeResource.SECONDS_PER_DAY / mainDaySeconds();
        }
        if (main.getWorldConfig().isGameTimePaused()) {
            return 0;
        }
        int sinceSunrise = now.get().toLocalTime().toSecondOfDay() - WorldTimeResource.SUNRISE_SECONDS;
        boolean light = sinceSunrise >= 0 && sinceSunrise < WorldTimeResource.DAYTIME_SECONDS;
        double speed = light
                ? WorldTimeResource.DAYTIME_SECONDS / (double) main.getDaytimeDurationSeconds()
                : WorldTimeResource.NIGHTTIME_SECONDS / (double) main.getNighttimeDurationSeconds();
        // The same store time() found: null only while the world loads.
        var store = main.getEntityStore().getStore();
        if (store == null) {
            return speed;
        }
        return speed * store.getResource(TimeResource.getResourceType()).getTimeDilationModifier();
    }

    @Override
    public Optional<LocalDateTime> time(String world) {
        return time(Universe.get().getWorld(world));
    }

    @Override
    public void setDay(String name, OptionalDouble seconds) {
        World world = Universe.get().getWorld(name);
        if (world == null) {
            return;
        }
        var hytales = world.getGameplayConfig().getWorldConfig();
        int half = (int) Math.max(1, Math.round(seconds.orElse(0) / 2));
        int day = seconds.isPresent() ? half : hytales.getDaytimeDurationSeconds();
        int night = seconds.isPresent() ? half : hytales.getNighttimeDurationSeconds();
        run(world, () -> {
            if (world.getDaytimeDurationSeconds() == day && world.getNighttimeDurationSeconds() == night) {
                return;
            }
            // Hytale has no setter for these. Its reader fills only the fields that are given.
            WorldConfig config = world.getWorldConfig();
            WorldConfig.CODEC.decode(
                    new BsonDocument("Version", new BsonInt32(WorldConfig.VERSION))
                            .append("DaytimeDurationSeconds", new BsonInt32(day))
                            .append("NighttimeDurationSeconds", new BsonInt32(night)),
                    config,
                    new ExtraInfo());
            config.markChanged();
        });
    }

    @Override
    public void setTime(String name, LocalDateTime time) {
        World world = Universe.get().getWorld(name);
        if (world == null) {
            return;
        }
        run(world, () -> {
            var store = world.getEntityStore().getStore();
            if (store == null) {
                return;
            }
            store.getResource(WorldTimeResource.getResourceType())
                    .setGameTime(time.toInstant(WorldTimeResource.ZONE_OFFSET), world, store);
        });
    }

    @Override
    public void setStopped(String name, boolean stopped) {
        World world = Universe.get().getWorld(name);
        if (world == null) {
            return;
        }
        run(world, () -> {
            WorldConfig config = world.getWorldConfig();
            if (config.isGameTimePaused() != stopped) {
                config.setGameTimePaused(stopped);
                config.markChanged();
            }
        });
    }

    private void run(World world, Runnable work) {
        world.execute(() -> {
            try {
                work.run();
            } catch (Throwable e) {
                log.error("The clock of " + world.getName() + " could not be set", e);
            }
        });
    }

    /** Only the instant may be read from another thread, not Hytale's date made from it. */
    private static Optional<LocalDateTime> time(World world) {
        if (world == null || !world.isAlive()) {
            return Optional.empty();
        }
        // A world is listed before its store is there.
        var store = world.getEntityStore().getStore();
        if (store == null) {
            return Optional.empty();
        }
        var time = store.getResource(WorldTimeResource.getResourceType());
        return Optional.ofNullable(time.getGameTime())
                .map(now -> LocalDateTime.ofInstant(now, WorldTimeResource.ZONE_OFFSET));
    }
}
