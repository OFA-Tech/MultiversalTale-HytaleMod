package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.protocol.packets.interface_.CustomUICommand;
import com.hypixel.hytale.protocol.packets.interface_.CustomUICommandType;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.ports.game.PlacesScreen;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Test;

class PlacesPageTest {

    @Test
    void stationsArePlainLabelsWithoutAnyEventBindings() {
        String name = "<b>Órbita</b> {x} %place";
        UIEventBuilder events = new UIEventBuilder();
        CustomUICommand[] commands =
                build(Optional.of(new PlacesView.StationList("Your space stations", List.of(name, name))), events);

        assertThat(commands)
                .filteredOn(
                        command -> command.type == CustomUICommandType.Append && "#Stations".equals(command.selector))
                .hasSize(3);
        assertThat(commands)
                .filteredOn(command -> command.selector != null && command.selector.startsWith("#Stations["))
                .extracting(command ->
                        BsonDocument.parse(command.data).getString("0").getValue())
                .containsExactly("Your space stations", name, name);
        assertThat(events.getEvents())
                .noneMatch(event -> event.selector != null && event.selector.contains("Stations"));
    }

    @Test
    void thePageSendsNoStationsHeadingWhenThereAreNone() {
        assertThat(build(Optional.empty(), new UIEventBuilder()))
                .filteredOn(command -> command.selector != null && command.selector.startsWith("#Stations"))
                .singleElement()
                .matches(command -> command.type == CustomUICommandType.Clear && "#Stations".equals(command.selector));
    }

    private static CustomUICommand[] build(Optional<PlacesView.StationList> stations, UIEventBuilder events) {
        UICommandBuilder commands = new UICommandBuilder();
        PlacesView view = new PlacesView(
                List.of(), Optional.empty(), List.of(), stations, List.of(), "", "", Optional.empty(), false, false);
        new PlacesPage(null, new PlacesScreen() {
                    @Override
                    public PlacesView view() {
                        return view;
                    }

                    @Override
                    public void act(String action) {}

                    @Override
                    public void hold(boolean on) {}

                    @Override
                    public void release() {}

                    @Override
                    public void onChange(Consumer<PlacesView> listener) {}

                    @Override
                    public void closed() {}
                })
                .build(null, commands, events, null);
        return commands.getCommands();
    }
}
