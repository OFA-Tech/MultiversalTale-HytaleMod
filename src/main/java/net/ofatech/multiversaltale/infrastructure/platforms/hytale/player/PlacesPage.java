package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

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
import java.util.List;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.ports.game.PlacesScreen;

/** Draws a {@link PlacesView}. Hytale's buttons only report a finished click, so giving up is a slider held at its end. */
final class PlacesPage extends InteractiveCustomUIPage<PlacesPage.Event> {

    private static final String FILES = "Pages/MultiversalTale/";
    private static final String SLIDER = "#GiveUpSlider";
    private static final String SLID = "slid";
    private static final String RELEASED = "released";

    private final PlacesScreen screen;

    PlacesPage(PlayerRef player, PlacesScreen screen) {
        super(player, CustomPageLifetime.CanDismiss, Event.CODEC);
        this.screen = screen;
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commands,
            @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store) {
        commands.append(FILES + "Places.ui");
        events.addEventBinding(
                CustomUIEventBindingType.ValueChanged,
                SLIDER,
                EventData.of(Event.ACTION, SLID).append(Event.VALUE, SLIDER + ".Value"),
                false);
        events.addEventBinding(
                CustomUIEventBindingType.MouseButtonReleased, SLIDER, EventData.of(Event.ACTION, RELEASED), false);
        click(events, "#ReturnNow", "return");
        draw(screen.view(), commands, events);
        screen.onChange(this::show);
    }

    @Override
    public void handleDataEvent(
            @Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Event event) {
        if (event.action == null) {
            return;
        }
        if (event.action.equals(SLID)) {
            screen.hold(PlacesScreen.heldAtEnd(event.value));
            return;
        }
        if (event.action.equals(RELEASED)) {
            screen.release();
        } else {
            screen.act(event.action);
        }
        show(screen.view());
    }

    @Override
    public void onDismiss(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        super.onDismiss(ref, store);
        screen.closed();
    }

    private void show(PlacesView view) {
        if (view.done()) {
            close();
            return;
        }
        UICommandBuilder commands = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        commands.clear("#Places");
        commands.clear("#Facts");
        commands.clear("#Sky");
        commands.clear("#Buttons");
        draw(view, commands, events);
        sendUpdate(commands, events, false);
    }

    private static void draw(PlacesView view, UICommandBuilder commands, UIEventBuilder events) {
        for (int i = 0; i < view.places().size(); i++) {
            PlacesView.Row place = view.places().get(i);
            String row = "#Places[" + i + "]";
            commands.append("#Places", FILES + "PlaceRow.ui");
            for (int level = 1; level <= place.depth(); level++) {
                commands.set(row + " #Indent" + level + ".Visible", true);
            }
            commands.set(row + " #Choose.Text", place.label());
            commands.set(row + " #Status.Text", place.status());
            commands.set(row + " #Chosen.Visible", place.chosen());
            click(events, row + " #Choose", "choose:" + place.id());
        }
        commands.set(
                "#PlaceTitle.Text",
                view.details().map(PlacesView.Details::title).orElse(""));
        commands.set(
                "#Dangers.Text", view.details().map(PlacesView.Details::dangers).orElse(""));
        List<String> facts = view.details().map(PlacesView.Details::facts).orElse(List.of());
        for (int i = 0; i < facts.size(); i++) {
            commands.append("#Facts", FILES + "PlaceFact.ui");
            commands.set("#Facts[" + i + "].Text", facts.get(i));
        }
        for (int i = 0; i < view.sky().size(); i++) {
            commands.append("#Sky", FILES + "PlaceFact.ui");
            commands.set("#Sky[" + i + "].Text", view.sky().get(i));
        }
        commands.clear("#Stations");
        view.stations().ifPresent(stations -> {
            commands.append("#Stations", FILES + "PlaceFact.ui");
            commands.set("#Stations[0].Text", stations.heading());
            for (int i = 0; i < stations.names().size(); i++) {
                commands.append("#Stations", FILES + "PlaceFact.ui");
                commands.set("#Stations[" + (i + 1) + "].Text", stations.names().get(i));
            }
        });
        for (int i = 0; i < view.buttons().size(); i++) {
            PlacesView.Button button = view.buttons().get(i);
            String control = "#Buttons[" + i + "] #Do";
            commands.append("#Buttons", FILES + "PlaceButton.ui");
            commands.set(control + ".Text", button.label());
            commands.set(control + ".Disabled", !button.enabled());
            click(events, control, button.action());
        }
        commands.set("#Note.Text", view.note());
        commands.set("#Credit.Text", view.credit());
        commands.set("#Return.Visible", view.survivorReturn().isPresent());
        view.survivorReturn().ifPresent(button -> {
            commands.set("#ReturnNow.Text", button.label());
            commands.set("#ReturnNow.Disabled", !button.enabled());
        });
        commands.set("#GiveUp.Visible", view.canGiveUp());
        commands.set(SLIDER + ".Value", 0);
    }

    private static void click(UIEventBuilder events, String control, String action) {
        events.addEventBinding(CustomUIEventBindingType.Activating, control, EventData.of(Event.ACTION, action));
    }

    static final class Event {

        static final String ACTION = "Action";
        static final String VALUE = "@Value";

        static final BuilderCodec<Event> CODEC = BuilderCodec.builder(Event.class, Event::new)
                .append(new KeyedCodec<>(ACTION, Codec.STRING), (event, value) -> event.action = value, e -> e.action)
                .add()
                .append(new KeyedCodec<>(VALUE, Codec.FLOAT), (event, value) -> event.value = value, e -> e.value)
                .add()
                .build();

        private String action;
        private Float value;
    }
}
