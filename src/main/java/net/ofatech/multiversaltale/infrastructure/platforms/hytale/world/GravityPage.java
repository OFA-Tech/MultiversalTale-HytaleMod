package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.function.Consumer;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.GravityBlocks;

final class GravityPage extends InteractiveCustomUIPage<GravityPage.Click> {
    private final Spot block;
    private final GravityBlocks.Rules rules;
    private final Consumer<GravityPage> opened;
    private final Consumer<GravityPage> closed;
    private GravityBlocks.View shown;

    GravityPage(
            PlayerRef player,
            Spot block,
            GravityBlocks.Rules rules,
            Consumer<GravityPage> opened,
            Consumer<GravityPage> closed) {
        super(player, CustomPageLifetime.CanDismiss, Click.CODEC);
        this.block = block;
        this.rules = rules;
        this.opened = opened;
        this.closed = closed;
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commands,
            @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store) {
        commands.append("Pages/MultiversalTale/GravityGenerator.ui");
        events.addEventBinding(CustomUIEventBindingType.Activating, "#SwitchOn", EventData.of("Action", "on"));
        events.addEventBinding(CustomUIEventBindingType.Activating, "#SwitchOff", EventData.of("Action", "off"));
        draw(commands, view(ref, store));
        opened.accept(this);
    }

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Click click) {
        if (near(ref, store) && ("on".equals(click.action) || "off".equals(click.action))) {
            rules.switchAt(player(), block, "on".equals(click.action));
        }
        refresh();
    }

    @Override
    public void onDismiss(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        closed.accept(this);
    }

    void refresh() {
        var ref = playerRef.getReference();
        if (ref == null || !ref.isValid() || !near(ref, ref.getStore())) {
            closed.accept(this);
            if (ref != null
                    && ref.isValid()
                    && block.world()
                            .equals(ref.getStore().getExternalData().getWorld().getName())) {
                close();
            }
            return;
        }
        var view = view(ref, ref.getStore());
        if (!view.equals(shown)) {
            UICommandBuilder commands = new UICommandBuilder();
            draw(commands, view);
            sendUpdate(commands, new UIEventBuilder(), false);
        }
    }

    private PlayerId player() {
        return PlayerId.of(playerRef.getUuid());
    }

    private boolean near(Ref<EntityStore> ref, Store<EntityStore> store) {
        return store.getExternalData().getWorld().getName().equals(block.world())
                && store.getComponent(ref, TransformComponent.getComponentType())
                                .getPosition()
                                .distanceSquared(block.x() + 0.5, block.y() + 0.5, block.z() + 0.5)
                        <= 64;
    }

    private GravityBlocks.View view(Ref<EntityStore> ref, Store<EntityStore> store) {
        var pos = store.getComponent(ref, TransformComponent.getComponentType()).getPosition();
        return rules.view(player(), block, new Spot(block.world(), pos.x(), pos.y(), pos.z()));
    }

    private void draw(UICommandBuilder commands, GravityBlocks.View view) {
        shown = view;
        commands.set("#Power.Text", view.power());
        commands.set("#Room.Text", view.room());
        commands.set("#SwitchOn.Visible", !view.on());
        commands.set("#SwitchOff.Visible", view.on());
        commands.set("#SwitchOn.Disabled", !view.allowed());
        commands.set("#SwitchOff.Disabled", !view.allowed());
    }

    static final class Click {
        static final BuilderCodec<Click> CODEC = BuilderCodec.builder(Click.class, Click::new)
                .append(
                        new KeyedCodec<>("Action", Codec.STRING),
                        (click, action) -> click.action = action,
                        click -> click.action)
                .add()
                .build();
        private String action;
    }
}
