package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.assetstore.AssetUpdateQuery;
import com.hypixel.hytale.assetstore.RawAsset;
import com.hypixel.hytale.assetstore.codec.ContainedAssetCodec;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.server.core.asset.type.gameplay.GameplayConfig;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementConfig;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Not seen in game. */
final class HytaleJumpRules implements HytaleJumps.Game {

    private final Log log;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    /** Guarded by this, with every write of a world's rules. */
    private boolean left;

    HytaleJumpRules(Log log) {
        this.log = log;
    }

    @Override
    public HytaleJumps.Numbers normal() {
        int index = GameplayConfig.getAssetMap()
                .getAsset(HytaleJumps.HYTALES)
                .getPlayerConfig()
                .getMovementConfigIndex();
        MovementConfig movement = MovementConfig.getAssetMap().getAsset(index);
        return new HytaleJumps.Numbers(
                movement.getId(),
                movement.getJumpForce(),
                movement.getMinFallSpeedToEngageRoll(),
                movement.getMaxFallSpeedRollFullMitigation(),
                movement.getMaxFallSpeedToEngageRoll());
    }

    private static final String PACK = "OFA-TECH:MultiversalTale";

    @Override
    public boolean savesClean() {
        return Universe.get().getWorldConfigProvider() instanceof HytaleSavedRules;
    }

    @Override
    public boolean loadMovement(String id, String parent, String json) {
        return MovementConfig.getAssetStore()
                .loadBuffersWithKeys(PACK, List.of(raw(id, parent, json)), AssetUpdateQuery.DEFAULT, false)
                .getFailedToLoadKeys()
                .isEmpty();
    }

    @Override
    public boolean loadRules(String id, String json) {
        return GameplayConfig.getAssetStore()
                .loadBuffersWithKeys(PACK, List.of(raw(id, HytaleJumps.HYTALES, json)), AssetUpdateQuery.DEFAULT, false)
                .getFailedToLoadKeys()
                .isEmpty();
    }

    @Override
    public boolean inUse(String id) {
        return Universe.get().getWorlds().values().stream()
                .anyMatch(world -> id.equals(world.getWorldConfig().getGameplayConfig()));
    }

    private static RawAsset<String> raw(String id, String parent, String json) {
        return new RawAsset<>(null, id, parent, 0, json.toCharArray(), null, ContainedAssetCodec.Mode.NONE);
    }

    @Override
    public void use(String name, String id, boolean changed, Runnable told, Consumer<Throwable> failed) {
        World world = Universe.get().getWorld(name);
        if (world == null || world == Universe.get().getDefaultWorld()) {
            return;
        }
        world.execute(() -> {
            try {
                synchronized (this) {
                    synchronized (world.getWorldConfig()) {
                        String now = world.getWorldConfig().getGameplayConfig();
                        if (left || now.equals(id) && !changed) {
                            return;
                        }
                        if (!now.equals(id)) {
                            // Rules somebody else gave this world stay.
                            if (!now.equals(HytaleJumps.HYTALES) && !now.startsWith(HytaleJumps.PREFIX)) {
                                if (warned.add(name)) {
                                    log.warn("The world " + name + " has the rules " + now
                                            + ", so its jump is left as it is");
                                }
                                return;
                            }
                            world.getWorldConfig().setGameplayConfig(id);
                            world.getWorldConfig().markChanged();
                        }
                    }
                }
                world.getPlayerRefs().forEach(this::tell);
                told.run();
            } catch (Throwable e) {
                failed.accept(e);
            }
        });
    }

    @Override
    public void leave(String name) {
        World world = Universe.get().getWorld(name);
        synchronized (this) {
            left = true;
            if (world == null) {
                return;
            }
            synchronized (world.getWorldConfig()) {
                if (!world.getWorldConfig().getGameplayConfig().startsWith(HytaleJumps.PREFIX)) {
                    return;
                }
                world.getWorldConfig().setGameplayConfig(HytaleJumps.HYTALES);
                world.getWorldConfig().markChanged();
            }
        }
        try {
            // For those who stay, when only the mod stops.
            world.execute(() -> world.getPlayerRefs().forEach(this::tell));
        } catch (RuntimeException e) {
            log.warn("The players of " + name + " keep its jump until they change world");
        }
    }

    /**
     * Only the jump and the landing speeds the client knows, in what the player has now and in what Hytale goes back to: a reset would
     * also take away the speed or flight another mod gave.
     */
    private void tell(PlayerRef player) {
        var ref = player.getReference();
        if (ref == null || !ref.isValid()) {
            return;
        }
        var store = ref.getStore();
        MovementManager movement = store.getComponent(ref, MovementManager.getComponentType());
        if (movement == null || movement.getSettings() == null || movement.getDefaultSettings() == null) {
            return;
        }
        int index = store.getExternalData()
                .getWorld()
                .getGameplayConfig()
                .getPlayerConfig()
                .getMovementConfigIndex();
        MovementConfig rules = MovementConfig.getAssetMap().getAsset(index);
        // ControlCore makes its jump percent of the default one; it stays that share of ours.
        float jump = HytaleJumps.kept(
                movement.getSettings().jumpForce, movement.getDefaultSettings().jumpForce, rules.getJumpForce());
        put(movement.getSettings(), rules);
        put(movement.getDefaultSettings(), rules);
        movement.getSettings().jumpForce = jump;
        movement.update(player.getPacketHandler());
    }

    private static void put(MovementSettings settings, MovementConfig rules) {
        settings.jumpForce = rules.getJumpForce();
        settings.minFallSpeedToEngageRoll = rules.getMinFallSpeedToEngageRoll();
        settings.maxFallSpeedToEngageRoll = rules.getMaxFallSpeedToEngageRoll();
    }
}
