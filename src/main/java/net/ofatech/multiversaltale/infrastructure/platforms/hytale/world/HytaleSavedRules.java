package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.WorldConfig;
import com.hypixel.hytale.server.core.universe.world.WorldConfigProvider;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/** Hytale's way of reading and writing a world's config, which never writes our jump rules. Not seen in game. */
public final class HytaleSavedRules implements WorldConfigProvider {

    private final WorldConfigProvider inner;

    public HytaleSavedRules(WorldConfigProvider inner) {
        this.inner = inner;
    }

    @Override
    public CompletableFuture<WorldConfig> load(Path savePath, String name) {
        return inner.load(savePath, name);
    }

    /** Hytale's own save reads the config before it returns, so ours are back right after. */
    @Override
    public CompletableFuture<Void> save(Path savePath, WorldConfig config, World world) {
        // HytaleJumpRules changes a world's rules under the same lock.
        synchronized (config) {
            return HytaleJumps.savedWithHytales(
                    config::getGameplayConfig, config::setGameplayConfig, () -> inner.save(savePath, config, world));
        }
    }
}
