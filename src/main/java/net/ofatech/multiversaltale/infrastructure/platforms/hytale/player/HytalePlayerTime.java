package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.protocol.InstantData;
import com.hypixel.hytale.protocol.packets.world.ClearEditorTimeOverride;
import com.hypixel.hytale.protocol.packets.world.UpdateEditorTimeOverride;
import com.hypixel.hytale.server.core.modules.time.WorldTimeResource;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import java.time.Instant;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.PlayerTime;

/**
 * Holds one player's sky to a fixed point of the day with a per-client time override
 * (Hytale's {@link UpdateEditorTimeOverride}), without touching the world clock.
 * <p>
 * Not seen in game: whether the game keeps the override across a world change is unknown,
 * so there is an in-game check row for it.
 */
public final class HytalePlayerTime implements PlayerTime {

    @Override
    public void show(PlayerId player, double dayProgress) {
        PlayerRef target = Universe.get().getPlayer(player.value());
        if (target == null) {
            return;
        }
        World world = Universe.get().getWorld(target.getWorldUuid());
        Instant fixed = dayProgressToWorldInstant(world, dayProgress);
        target.getPacketHandler().write(new UpdateEditorTimeOverride(toInstantData(fixed), true));
    }

    /**
     * Hytale's own instant for a share of the day, on the world's current day, so the moon phase
     * matches the sky the player sees instead of an epoch date.
     */
    private static Instant dayProgressToWorldInstant(World world, double dayProgress) {
        if (world != null) {
            var store = world.getEntityStore().getStore();
            if (store != null) {
                var time = store.getResource(WorldTimeResource.getResourceType());
                if (time != null) {
                    return time.dayProgressToInstant(dayProgress);
                }
            }
        }
        return Instant.EPOCH.plusNanos((long) (dayProgress * WorldTimeResource.NANOS_PER_DAY));
    }

    @Override
    public void clear(PlayerId player) {
        PlayerRef target = Universe.get().getPlayer(player.value());
        if (target == null) {
            return;
        }
        target.getPacketHandler().write(new ClearEditorTimeOverride());
    }

    private static InstantData toInstantData(Instant instant) {
        return new InstantData(instant.getEpochSecond(), instant.getNano());
    }
}
