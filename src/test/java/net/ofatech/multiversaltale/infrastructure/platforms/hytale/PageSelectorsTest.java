package net.ofatech.multiversaltale.infrastructure.platforms.hytale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomUICommand;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBinding;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.StarMap;
import net.ofatech.multiversaltale.domain.model.room.AirMakerView;
import net.ofatech.multiversaltale.domain.model.space.SpaceView;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerScreen;
import net.ofatech.multiversaltale.domain.ports.game.GravityBlocks;
import net.ofatech.multiversaltale.domain.ports.game.PlacesScreen;
import net.ofatech.multiversaltale.domain.ports.game.SpaceScreen;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;

/**
 * The client disconnects on a selector that finds no box, and sets or binds the wrong box when two share the id it
 * reaches for. Draws and redraws each of our own pages and follows every selector through the .ui files.
 */
class PageSelectorsTest {

    private static final String HYTALE = "net.ofatech.multiversaltale.infrastructure.platforms.hytale.";

    private final Box root = new Box("");
    private final Set<String> faults = new TreeSet<>();

    @Test
    void everyPageOfOursIsDrawnHere() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            assertThat(files.filter(Files::isRegularFile).filter(file -> {
                        try {
                            return Pattern.compile("extends \\w*(CustomUIPage|CustomUIHud)\\b")
                                    .matcher(Files.readString(file))
                                    .find();
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    }))
                    .extracting(file -> file.getFileName().toString())
                    .containsExactlyInAnyOrder(
                            "PlacesPage.java", "SpacePage.java", "AirMakerPage.java", "GravityPage.java");
        }
    }

    @Test
    void thePlacesPage() throws Exception {
        inGame(viewer -> {
            PlacesScreen screen = mock(PlacesScreen.class);
            PlacesView.Button button = new PlacesView.Button("go", "Go", true);
            List<PlacesView.Row> rows = List.of(
                    new PlacesView.Row("a", "A", "", true, 0), new PlacesView.Row("b", "B", "here", false, deepest()));
            PlacesView full = new PlacesView(
                    rows,
                    Optional.of(new PlacesView.Details("A", List.of("one", "two"), "cold")),
                    List.of("sky", "sky"),
                    Optional.of(new PlacesView.StationList("Stations", List.of("s", "t"))),
                    List.of(button, button),
                    "note",
                    "credit",
                    Optional.of(button),
                    true,
                    false);
            when(screen.view()).thenReturn(full);
            Consumer<PlacesView> redraw = opened(viewer, "player.PlacesPage", screen, PlacesScreen.class);
            redraw.accept(full);
            redraw.accept(full);
            assertThat(faults).isEmpty();
        });
    }

    @Test
    void theSpacePage() throws Exception {
        inGame(viewer -> {
            SpaceScreen screen = mock(SpaceScreen.class);
            PlacesView.Button button = new PlacesView.Button("go", "Go", true);
            SpaceView full = new SpaceView(
                    List.of("one", "two"),
                    Optional.of(new SpaceView.Ways(Optional.of(button), button, Optional.of(button))),
                    true,
                    "note");
            when(screen.view()).thenReturn(full);
            Consumer<SpaceView> redraw = opened(viewer, "player.SpacePage", screen, SpaceScreen.class);
            redraw.accept(full);
            redraw.accept(full);
            assertThat(faults).isEmpty();
        });
    }

    @Test
    void theAirMakerPage() throws Exception {
        inGame(viewer -> {
            AirMakerScreen screen = mock(AirMakerScreen.class);
            AirMakerView full = new AirMakerView("on", "big", true, true, true, "note", false);
            when(screen.view()).thenReturn(full);
            Consumer<AirMakerView> redraw = opened(viewer, "room.AirMakerPage", screen, AirMakerScreen.class);
            redraw.accept(full);
            assertThat(faults).isEmpty();
        });
    }

    @Test
    void theGravityPage() throws Exception {
        inGame(viewer -> {
            GravityBlocks.Rules rules = mock(GravityBlocks.Rules.class);
            when(rules.view(any(), any(), any()))
                    .thenReturn(
                            new GravityBlocks.View("on", "room", true, true),
                            new GravityBlocks.View("off", "room", false, true));
            Consumer<Object> none = page -> {};
            var page = page(
                    "world.GravityPage",
                    new Class<?>[] {
                        PlayerRef.class, Spot.class, GravityBlocks.Rules.class, Consumer.class, Consumer.class
                    },
                    viewer,
                    new Spot("home", 0, 0, 0),
                    rules,
                    none,
                    none);
            build(page, viewer.getReference());
            Method refresh = page.getClass().getDeclaredMethod("refresh");
            refresh.setAccessible(true);
            refresh.invoke(page);
            assertThat(faults).isEmpty();
        });
    }

    private interface Game {
        void play(PlayerRef viewer) throws Exception;
    }

    /** The game's component types stay faked while a page redraws, not only while it is built. */
    private static void inGame(Game game) throws Exception {
        try (var players = mockStatic(Player.class);
                var transforms = mockStatic(TransformComponent.class)) {
            game.play(viewer(players, transforms));
        }
    }

    /** Builds the page and hands back its redraw, which it gave to its screen. */
    @SuppressWarnings("unchecked")
    private <S, V> Consumer<V> opened(PlayerRef viewer, String name, S screen, Class<S> type) throws Exception {
        List<Consumer<V>> listener = new ArrayList<>();
        var page = page(name, new Class<?>[] {PlayerRef.class, type}, viewer, screen);
        build(page, viewer.getReference());
        mockingDetails(screen).getInvocations().stream()
                .filter(call -> call.getMethod().getName().equals("onChange"))
                .forEach(call -> listener.add(call.getArgument(0)));
        assertThat(listener).hasSize(1);
        // a page redraws only while it is still the open one
        Player player = viewer.getReference().getStore().getComponent(viewer.getReference(), Player.getComponentType());
        when(player.getPageManager().getCustomPage()).thenReturn(page);
        return view -> listener.getFirst().accept(view);
    }

    @SuppressWarnings("unchecked")
    private static PlayerRef viewer(
            org.mockito.MockedStatic<Player> players, org.mockito.MockedStatic<TransformComponent> transforms) {
        ComponentType<EntityStore, Player> playerType = mock(ComponentType.class);
        ComponentType<EntityStore, TransformComponent> transformType = mock(ComponentType.class);
        players.when(Player::getComponentType).thenReturn(playerType);
        transforms.when(TransformComponent::getComponentType).thenReturn(transformType);
        Ref<EntityStore> ref = mock(Ref.class);
        Store<EntityStore> store = mock(Store.class);
        EntityStore data = mock(EntityStore.class);
        World world = mock(World.class);
        Player player = mock(Player.class, RETURNS_DEEP_STUBS);
        TransformComponent transform = mock(TransformComponent.class);
        when(ref.isValid()).thenReturn(true);
        when(ref.getStore()).thenReturn(store);
        when(store.getExternalData()).thenReturn(data);
        when(data.getWorld()).thenReturn(world);
        when(world.getName()).thenReturn("home");
        org.mockito.Mockito.doAnswer(call -> {
                    call.<Runnable>getArgument(0).run();
                    return null;
                })
                .when(world)
                .execute(any());
        when(store.getComponent(ref, playerType)).thenReturn(player);
        when(store.getComponent(ref, transformType)).thenReturn(transform);
        when(transform.getPosition()).thenReturn(new Vector3d(0.5, 0.5, 0.5));
        PlayerRef viewer = mock(PlayerRef.class);
        when(viewer.getReference()).thenReturn(ref);
        when(viewer.getUuid()).thenReturn(new UUID(0, 1));
        return viewer;
    }

    /** The real page, except that what it would send to the client is applied to the boxes here. */
    private InteractiveCustomUIPage<?> page(String name, Class<?>[] types, Object... args) throws Exception {
        Constructor<?> constructor = Class.forName(HYTALE + name).getDeclaredConstructor(types);
        return (InteractiveCustomUIPage<?>) mock(
                constructor.getDeclaringClass(),
                withSettings().useConstructor(args).defaultAnswer(this::answer));
    }

    private Object answer(InvocationOnMock call) throws Throwable {
        return switch (call.getMethod().getName()) {
            case "sendUpdate" -> {
                UIEventBuilder events = null;
                for (Object arg : call.getRawArguments()) {
                    if (arg instanceof UIEventBuilder bound) {
                        events = bound;
                    }
                }
                apply(call.getArgument(0), events);
                yield null;
            }
            case "close" -> null;
            default -> call.callRealMethod();
        };
    }

    private void build(InteractiveCustomUIPage<?> page, Ref<EntityStore> ref) {
        UICommandBuilder commands = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        page.build(ref, commands, events, ref.getStore());
        apply(commands, events);
    }

    private static int deepest() throws Exception {
        Field limit = StarMap.class.getDeclaredField("DEEPEST");
        limit.setAccessible(true);
        return limit.getInt(null);
    }

    private void apply(UICommandBuilder commands, UIEventBuilder events) {
        assertThat(commands.getCommands()).isNotEmpty();
        for (CustomUICommand command : commands.getCommands()) {
            switch (command.type) {
                case Append -> {
                    Box into = command.selector == null ? root : find(command.selector, "append");
                    if (into != null) {
                        into.children.addAll(read(command.text).children);
                    }
                }
                case Set -> find(withoutProperty(command.selector), "set");
                case Clear -> {
                    Box box = find(command.selector, "clear");
                    if (box != null) {
                        box.children.clear();
                    }
                }
                default -> faults.add("command this test does not follow: " + command.type);
            }
        }
        if (events == null) {
            return;
        }
        for (CustomUIEventBinding event : events.getEvents()) {
            find(event.selector, "bind");
            if (event.data != null) {
                Matcher read = Pattern.compile("\"@\\w+\":\\s*\"(#[^\"]+)\"").matcher(event.data);
                while (read.find()) {
                    find(withoutProperty(read.group(1)), "read");
                }
            }
        }
    }

    private static String withoutProperty(String selector) {
        return selector.replaceAll("\\.[A-Za-z]\\w*$", "");
    }

    private Box find(String selector, String why) {
        Box box = root;
        for (String step : selector.split(" ")) {
            Matcher part = Pattern.compile("#(\\w+)(?:\\[(\\d+)])?").matcher(step);
            List<Box> found = new ArrayList<>();
            if (part.matches()) {
                box.all(part.group(1), found);
            }
            if (found.size() != 1) {
                faults.add(why + " " + selector + " finds " + found.size() + " boxes");
                return null;
            }
            box = found.getFirst();
            if (part.group(2) != null) {
                int child = Integer.parseInt(part.group(2));
                if (child >= box.children.size()) {
                    faults.add(why + " " + selector + " finds no child " + child);
                    return null;
                }
                box = box.children.get(child);
            }
        }
        return box;
    }

    /** As much of a .ui file as a selector needs: which element with which id holds which. */
    private static Box read(String path) {
        String text;
        try (InputStream in = PageSelectorsTest.class.getResourceAsStream("/Common/UI/Custom/" + path)) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?m)//.*$", "");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Box file = new Box("");
        Deque<Box> open = new ArrayDeque<>(List.of(file));
        int line = 0;
        for (int at = 0; at < text.length(); at++) {
            char c = text.charAt(at);
            if (c == '{') {
                Matcher id = Pattern.compile("#(\\w+)\\s*$").matcher(text.substring(line, at));
                Box box = new Box(id.find() ? id.group(1) : "");
                open.peek().children.add(box);
                open.push(box);
            } else if (c == '}') {
                open.pop();
            }
            if (c == '{' || c == '}' || c == ';') {
                line = at + 1;
            }
        }
        return file;
    }

    private static final class Box {
        final String id;
        final List<Box> children = new ArrayList<>();

        Box(String id) {
            this.id = id;
        }

        void all(String wanted, List<Box> found) {
            for (Box child : children) {
                if (child.id.equals(wanted)) {
                    found.add(child);
                }
                child.all(wanted, found);
            }
        }
    }
}
