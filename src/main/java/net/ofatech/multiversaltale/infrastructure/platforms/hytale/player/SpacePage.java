package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.Anchor;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.model.space.SpaceView;
import net.ofatech.multiversaltale.domain.ports.game.PlacesScreen;
import net.ofatech.multiversaltale.domain.ports.game.SpaceScreen;

/** Draws a {@link SpaceScreen}. Its buttons and slider work as those of the Places page. */
final class SpacePage extends InteractiveCustomUIPage<PlacesPage.Event> {

    private static final String FILES = "Pages/MultiversalTale/";
    private static final String SLIDER = "#GiveUpSlider";
    private static final String SLID = "slid";
    private static final String RELEASED = "released";

    private final SpaceScreen screen;

    SpacePage(PlayerRef player, SpaceScreen screen) {
        super(player, CustomPageLifetime.CanDismiss, PlacesPage.Event.CODEC);
        this.screen = screen;
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commands,
            @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store) {
        commands.append(FILES + "Space.ui");
        events.addEventBinding(
                CustomUIEventBindingType.ValueChanged,
                SLIDER,
                EventData.of(PlacesPage.Event.ACTION, SLID).append(PlacesPage.Event.VALUE, SLIDER + ".Value"),
                false);
        events.addEventBinding(
                CustomUIEventBindingType.MouseButtonReleased,
                SLIDER,
                EventData.of(PlacesPage.Event.ACTION, RELEASED),
                false);
        click(events, "#CallGroup", "call:group");
        click(events, "#CallNear", "call:near");
        click(events, "#ReturnNow", "return");
        draw(screen.view(), commands);
        screen.onChange(this::show);
    }

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull PlacesPage.Event event) {
        if (event.action == null) {
            return;
        }
        if (event.action.equals(SLID)) {
            screen.hold(PlacesScreen.heldAtEnd(event.value));
            return;
        }
        boolean released = event.action.equals(RELEASED);
        if (released) {
            screen.release();
        } else {
            screen.act(event.action);
        }
        SpaceView now = screen.view();
        show(new SpaceView(now.lines(), now.ways(), released, now.note()));
    }

    @Override
    public void onDismiss(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        super.onDismiss(ref, store);
        screen.closed();
    }

    /** An update for a page that is not open any more disconnects the player, so both are one task of their world. */
    private void show(SpaceView view) {
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            return;
        }
        Store<EntityStore> store = ref.getStore();
        store.getExternalData().getWorld().execute(() -> {
            if (!ref.isValid()) {
                return;
            }
            Player player = store.getComponent(ref, Player.getComponentType());
            if (player == null || player.getPageManager().getCustomPage() != this) {
                return;
            }
            UICommandBuilder commands = new UICommandBuilder();
            commands.clear("#Lines");
            draw(view, commands);
            sendUpdate(commands, false);
        });
    }

    private static void draw(SpaceView view, UICommandBuilder commands) {
        List<String> lines = view.lines();
        for (int i = 0; i < lines.size(); i++) {
            commands.append("#Lines", FILES + "PlaceFact.ui");
            commands.set("#Lines[" + i + "].Text", lines.get(i));
        }
        Anchor size = new Anchor();
        size.setWidth(Value.of(420));
        int noteHeight = view.note().isEmpty() ? 0 : 40;
        size.setHeight(Value.of((view.ways().isPresent() ? 540 : 380) + noteHeight));
        commands.setObject("#Panel.Anchor", size);
        commands.set("#Note.Visible", !view.note().isEmpty());
        commands.set("#Note.Text", view.note());
        commands.set("#Ways.Visible", view.ways().isPresent());
        view.ways().ifPresent(ways -> {
            commands.set("#CallGroup.Visible", ways.group().isPresent());
            commands.set("#Return.Visible", ways.goBack().isPresent());
            ways.goBack().ifPresent(button -> goBack(button, commands));
        });
        if (view.letGo()) {
            commands.set(SLIDER + ".Value", 0);
        }
    }

    private static void goBack(PlacesView.Button button, UICommandBuilder commands) {
        commands.set("#ReturnNow.Text", button.label());
        commands.set("#ReturnNow.Disabled", !button.enabled());
    }

    private static void click(UIEventBuilder events, String control, String action) {
        events.addEventBinding(
                CustomUIEventBindingType.Activating, control, EventData.of(PlacesPage.Event.ACTION, action));
    }
}
