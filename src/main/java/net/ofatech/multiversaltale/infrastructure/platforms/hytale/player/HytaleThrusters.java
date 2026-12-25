package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.TargetUtil;
import java.util.Optional;
import java.util.function.Consumer;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.danger.SuitKinds;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.game.Thrusters;

/** The item {@code MT_Thruster_Control} names our interaction for both mouse buttons. Not seen in game. */
public final class HytaleThrusters implements Thrusters {

    private static final String INTERACTION = "MT_Thruster";

    private final JavaPlugin plugin;
    private final SuitKinds suits;

    public HytaleThrusters(JavaPlugin plugin, SuitKinds suits) {
        this.plugin = plugin;
        this.suits = suits;
    }

    @Override
    public void onPress(Consumer<Press> action) {
        BuilderCodec<Push> codec = BuilderCodec.builder(
                        Push.class, () -> new Push(action, suits), SimpleInstantInteraction.CODEC)
                .append(
                        new KeyedCodec<>("Brake", Codec.BOOLEAN),
                        (push, brake) -> push.brake = brake,
                        push -> push.brake)
                .add()
                .build();
        plugin.getCodecRegistry(Interaction.CODEC).register(INTERACTION, Push.class, codec);
    }

    private static final class Push extends SimpleInstantInteraction {

        private final Consumer<Press> action;
        private final SuitKinds suits;
        private boolean brake;

        Push(Consumer<Press> action, SuitKinds suits) {
            this.action = action;
            this.suits = suits;
        }

        @Override
        protected void firstRun(
                @Nonnull InteractionType type,
                @Nonnull InteractionContext context,
                @Nonnull CooldownHandler cooldowns) {
            var commands = context.getCommandBuffer();
            var entity = context.getEntity();
            PlayerRef player = commands == null ? null : commands.getComponent(entity, PlayerRef.getComponentType());
            if (player != null) {
                action.accept(new HytalePress(PlayerId.of(player.getUuid()), entity, commands, brake, suits));
            }
        }

        /** The default would push a second time. */
        @Override
        protected void simulateFirstRun(
                @Nonnull InteractionType type,
                @Nonnull InteractionContext context,
                @Nonnull CooldownHandler cooldowns) {}
    }

    private record HytalePress(
            PlayerId player,
            Ref<EntityStore> entity,
            CommandBuffer<EntityStore> commands,
            boolean brake,
            SuitKinds suits)
            implements Press {

        @Override
        public Optional<Suit> suit() {
            return WornSuit.of(entity, commands, suits).map(WornSuit::suit);
        }

        @Override
        public void keepGas(double seconds) {
            WornSuit.of(entity, commands, suits).ifPresent(worn -> worn.keepGas(seconds));
        }

        @Override
        public Vec look() {
            var direction = TargetUtil.getLook(entity, commands).getDirection();
            return new Vec(direction.x(), direction.y(), direction.z());
        }
    }
}
