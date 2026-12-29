package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.SpaceScreen;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlayerData;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SpaceModuleTest {

    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private final FakeBody ana = new FakeBody(new Spot("default", 0, 0, 0));
    private final List<SpaceScreen> opened = new ArrayList<>();
    private final List<List<String>> pushed = new ArrayList<>();
    private SpaceModule space;

    @BeforeEach
    void start() {
        Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(), List.of()));
        Dangers registry = new Dangers(new RecordingLog());
        DangerModule dangers = new DangerModule(
                new PlaceExposure(places, SettledAir.of(places)), turns::add, registry, NoZones.make(), events);
        DriftModule drifting = new DriftModule(
                places,
                everyTick -> {},
                new OpenBodies(places, null, null),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        CallModule calls = new CallModule(
                turns::add,
                places,
                drifting,
                dangers,
                new FakePlayerData(),
                new FakeClock(),
                source -> {},
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        space = new SpaceModule(
                turns::add,
                drifting,
                dangers,
                registry,
                calls,
                (player, screen) -> opened.add(screen),
                (player, key) -> key,
                null,
                new GiveUpModule(turns::add, drifting, dangers, new FakeClock(), events),
                null,
                new FakeClock());
        Capabilities none = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.empty();
            }
        };
        ModuleContext context = new ModuleContext(none, null, events, null, new RecordingLog());
        calls.setup(context);
        space.setup(context);
    }

    @Test
    void theScreenShowsTheGasAndFollowsItWhileOpen() {
        ana.suit = Optional.of(Suit.basic(Suit.BASIC_GAS / 2));
        second();
        space.open(ana.player());
        assertThat(opened).hasSize(1);
        SpaceScreen screen = opened.getFirst();
        screen.onChange(view -> pushed.add(view.lines()));

        assertThat(screen.view().lines()).containsExactly("multiversaltale.suit.gas");

        ana.suit = Optional.empty();
        second();
        second();

        assertThat(pushed).containsExactly(List.of("multiversaltale.space.nothing"));
    }

    @Test
    void otherModsReadTheSuitGasThroughTheApi() {
        ana.suit = Optional.of(Suit.basic(Suit.BASIC_GAS / 2));
        second();

        SpaceApiService api = new SpaceApiService(space, null, null, null, null, null);
        assertThat(api.state(ana.player()).gasPercent()).hasValue(50);
    }

    @Test
    void aClosedScreenOrAGonePlayerIsNoLongerFollowed() {
        second();
        space.open(ana.player());
        opened.getFirst().onChange(view -> pushed.add(view.lines()));
        opened.getFirst().closed();
        space.open(ana.player());
        opened.getLast().onChange(view -> pushed.add(view.lines()));
        events.publish(new PlayerLeft(new PlayerInfo(ana.player(), "Ana")));

        ana.suit = Optional.of(Suit.basic(100));
        second();

        assertThat(pushed).isEmpty();
    }

    private void second() {
        turns.forEach(turn -> turn.accept(ana));
    }
}
