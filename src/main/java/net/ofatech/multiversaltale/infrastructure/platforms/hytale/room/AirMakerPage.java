package net.ofatech.multiversaltale.infrastructure.platforms.hytale.room;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.room.AirMakerView;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerScreen;

/** Draws an {@link AirMakerView}. */
final class AirMakerPage extends InteractiveCustomUIPage<AirMakerPage.Event> {

    private static final String ON = "on";
    private static final String OFF = "off";
    private static final String WAY = "way";

    private final AirMakerScreen screen;

    AirMakerPage(PlayerRef player, AirMakerScreen screen) {
        super(player, CustomPageLifetime.CanDismiss, Event.CODEC);
        this.screen = screen;
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commands,
            @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store) {
        commands.append("Pages/MultiversalTale/AirMaker.ui");
        // One button each, so a click on an old picture never does the opposite of what it said.
        click(events, "#SwitchOn", ON);
        click(events, "#SwitchOff", OFF);
        click(events, "#ShowWay", WAY);
        draw(screen.view(), commands);
        screen.onChange(this::show);
    }

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Event event) {
        switch (event.action) {
            case ON -> screen.switchTo(true);
            case OFF -> screen.switchTo(false);
            case WAY -> screen.showWay();
            case null, default -> {
                return;
            }
        }
        show(screen.view());
    }

    @Override
    public void onDismiss(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        super.onDismiss(ref, store);
        screen.closed();
    }

    private void show(AirMakerView view) {
        if (view.gone()) {
            close();
            return;
        }
        UICommandBuilder commands = new UICommandBuilder();
        draw(view, commands);
        sendUpdate(commands, new UIEventBuilder(), false);
    }

    private static void draw(AirMakerView view, UICommandBuilder commands) {
        commands.set("#State.Text", view.state());
        commands.set("#Size.Text", view.size());
        commands.set("#Note.Text", view.note());
        commands.set("#SwitchOn.Visible", !view.on());
        commands.set("#SwitchOff.Visible", view.on());
        commands.set("#SwitchOn.Disabled", !view.maySwitch());
        commands.set("#SwitchOff.Disabled", !view.maySwitch());
        commands.set("#ShowWay.Disabled", !view.hasWay());
    }

    private static void click(UIEventBuilder events, String control, String action) {
        events.addEventBinding(CustomUIEventBindingType.Activating, control, EventData.of(Event.ACTION, action));
    }

    static final class Event {

        static final String ACTION = "Action";

        static final BuilderCodec<Event> CODEC = BuilderCodec.builder(Event.class, Event::new)
                .append(new KeyedCodec<>(ACTION, Codec.STRING), (event, value) -> event.action = value, e -> e.action)
                .add()
                .build();

        private String action;
    }
}
