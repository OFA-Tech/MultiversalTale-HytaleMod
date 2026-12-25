package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.Breathing;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBreathing;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import org.junit.jupiter.api.Test;

class AirModuleTest {

    private static final Spot ON_THE_MOON = new Spot("test_moon", 1, 2, 3);
    private static final Spot IN_THE_FOG = new Spot("test_fog", 1, 2, 3);
    private static final Spot AT_HOME = new Spot("default", 1, 2, 3);

    private static final PlayerId PLAYER = PlayerId.of(new UUID(0, 1));

    private final FakeBreathing breathing = new FakeBreathing();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final AirModule module = new AirModule(
            SettledAir.of(Places.withoutOwners(() -> new PlaceCatalog(
                    List.of(
                            place("test:moon", new Fact.Known<>(3e-10, "", Optional.empty())),
                            place("test:fog", new Fact.Unknown<>("?"))),
                    List.of()))),
            breathing);

    @Test
    void gasWithoutAirCoverIsNoBreath() {
        start(settings);
        settings.speed(Danger.AIR, 1);
        Suit coldOnly = new Suit(java.util.Map.of("multiversaltale:cold", 1.0), 600, 600, false);

        assertThat(breathing.stopped.test(new Breathing.Breather(PLAYER, ON_THE_MOON, coldOnly)))
                .isTrue();
    }

    @Test
    void theDangerShipsOff() {
        start(settings);

        assertThat(breathing.stopped.test(without(ON_THE_MOON))).isFalse();
    }

    @Test
    void switchedOnItStopsBreathOnlyWhereThereIsNoAir() {
        start(settings);
        settings.speed(Danger.AIR, 1);

        assertThat(breathing.stopped.test(without(ON_THE_MOON))).isTrue();
        assertThat(breathing.stopped.test(without(IN_THE_FOG))).isFalse();
        assertThat(breathing.stopped.test(without(AT_HOME))).isFalse();
    }

    @Test
    void aSuitGivesBreathOnlyWhileItHasGas() {
        start(settings);
        settings.speed(Danger.AIR, 1);

        assertThat(breathing.stopped.test(new Breathing.Breather(PLAYER, ON_THE_MOON, Suit.basic(1))))
                .isFalse();
        assertThat(breathing.stopped.test(new Breathing.Breather(PLAYER, ON_THE_MOON, Suit.basic(0))))
                .isTrue();
    }

    @Test
    void theSwitchReachesPlayersWhoStandStill() {
        start(settings);

        settings.speed(Danger.AIR, 1);
        settings.speed(Danger.AIR, 0);

        assertThat(breathing.askedAgain).isEqualTo(2);
        assertThat(breathing.stopped.test(without(ON_THE_MOON))).isFalse();
    }

    @Test
    void withoutTheSettingNobodyLosesTheirBreath() {
        start(null);

        assertThat(breathing.stopped.test(without(ON_THE_MOON))).isFalse();
    }

    @Test
    void shuttingDownStopsListening() {
        start(settings);

        module.shutdown();

        assertThat(settings.listeners).isEmpty();
    }

    private static Breathing.Breather without(Spot spot) {
        return new Breathing.Breather(PLAYER, spot, Suit.NONE);
    }

    private void start(FakePlaceSettings found) {
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(found).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, null, null, null);
        module.setup(context);
        module.start(context);
    }

    private static PlaceSheet place(String id, Fact<Double> pressure) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                id,
                "name",
                "terrain",
                "weather",
                unknown,
                pressure,
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                false,
                List.of());
    }
}
