package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec.Builder;
import com.hypixel.hytale.protocol.BlockPosition;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.util.Optional;
import java.util.function.BiConsumer;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.RealmPortals;

/** Registers {@code MT_EnterRealm} and {@code MT_LeaveRealm} for a pack's own block or item. Not seen in game. */
public final class HytaleRealmPortals implements RealmPortals {

    private static final String ENTER = "MT_EnterRealm";
    private static final String LEAVE = "MT_LeaveRealm";

    private final JavaPlugin plugin;

    public HytaleRealmPortals(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onEnterRealm(RealmPortals.RealmEnter entered) {
        registerEnter(entered);
    }

    @Override
    public void onLeaveRealm(BiConsumer<PlayerId, Optional<Spot>> left) {
        registerLeave(left);
    }

    private void registerEnter(RealmPortals.RealmEnter action) {
        Builder<Portal> builder = BuilderCodec.builder(
                        Portal.class, () -> new Portal(action, null), SimpleInstantInteraction.CODEC)
                .append(
                        new KeyedCodec<>("Realm", Codec.STRING),
                        (portal, realm) -> portal.realm = realm,
                        portal -> portal.realm)
                .add();
        plugin.getCodecRegistry(Interaction.CODEC).register(ENTER, Portal.class, builder.build());
    }

    private void registerLeave(BiConsumer<PlayerId, Optional<Spot>> action) {
        Builder<Portal> builder =
                BuilderCodec.builder(Portal.class, () -> new Portal(null, action), SimpleInstantInteraction.CODEC);
        plugin.getCodecRegistry(Interaction.CODEC).register(LEAVE, Portal.class, builder.build());
    }

    private static final class Portal extends SimpleInstantInteraction {
        private final RealmPortals.RealmEnter enter;
        private final BiConsumer<PlayerId, Optional<Spot>> leave;
        private String realm;

        Portal(RealmPortals.RealmEnter enter, BiConsumer<PlayerId, Optional<Spot>> leave) {
            this.enter = enter;
            this.leave = leave;
        }

        @Override
        protected void firstRun(
                @Nonnull InteractionType type,
                @Nonnull InteractionContext context,
                @Nonnull CooldownHandler cooldowns) {
            var commands = context.getCommandBuffer();
            var entity = context.getEntity();
            PlayerRef player = commands == null ? null : commands.getComponent(entity, PlayerRef.getComponentType());
            if (player == null) {
                return;
            }
            PlayerId id = PlayerId.of(player.getUuid());
            // A walk-into (CollisionEnter) may not name a target block; then there is no block spot to check.
            Optional<Spot> spot = Optional.empty();
            BlockPosition target = context.getTargetBlock();
            if (target != null && commands != null) {
                spot = Optional.of(
                        new Spot(commands.getExternalData().getWorld().getName(), target.x, target.y, target.z));
            }
            if (enter != null) {
                enter.enter(id, realm, spot);
            } else if (leave != null) {
                leave.accept(id, spot);
            }
        }

        /** The default would run a second time. */
        @Override
        protected void simulateFirstRun(
                @Nonnull InteractionType type,
                @Nonnull InteractionContext context,
                @Nonnull CooldownHandler cooldowns) {}
    }
}
