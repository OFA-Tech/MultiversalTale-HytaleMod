package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StormModuleTest {

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeClock clock = new FakeClock();
    private final FakeMessenger messenger = new FakeMessenger();
    private final DomainEventBus events = new DomainEventBus(new RecordingLog());
    private final FakeBody body = new FakeBody(new Spot("default", 0, 70, 0));
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private Optional<String> shown = Optional.of(PlanetWeather.STORM);
    /** 0 marks at every chance, right beside the column's middle when 0.5. */
    private double roll = 0.5;

    private double chance = 0;
    private boolean fullRoom;

    @BeforeEach
    void start() {
        settings.weatherHurts = true;
        Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(), List.of()));
        StormModule module = new StormModule(
                world -> shown,
                places,
                (player, head) -> fullRoom,
                messenger,
                (player, key) -> key,
                clock,
                this::random);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> type) {
                Object found = type == PlaceSettings.class
                        ? settings
                        : type == net.ofatech.multiversaltale.domain.ports.game.Bodies.class
                                ? (net.ofatech.multiversaltale.domain.ports.game.Bodies) turns::add
                                : null;
                return Optional.ofNullable(found).map(type::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, new RecordingLog());
        module.setup(context);
        module.start(context);
    }

    private int draws;

    /** The first draw of a turn is the chance, the next two the place. */
    private double random() {
        return draws++ % 3 == 0 ? chance : roll;
    }

    private void seconds(int count) {
        for (int i = 0; i < count; i++) {
            clock.now = clock.now.plusSeconds(1);
            draws = 0;
            turns.forEach(turn -> turn.accept(body));
        }
    }

    @Test
    void nothingHitsInTheFirstMinuteAndAWarningComesAtOnce() {
        seconds(1);
        assertThat(messenger.textsTo(body.player())).containsExactly("multiversaltale.sky.storm.danger");

        seconds(59);
        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();

        seconds(8);
        assertThat(body.shown).contains(LivingBody.Sign.MARK, LivingBody.Sign.STRIKE);
        assertThat(body.struck).isPositive();
        assertThat(messenger.textsTo(body.player())).hasSize(1);
    }

    @Test
    void theHitComesThreeSecondsAfterTheMarkAndAtMostAQuarterInFive() {
        seconds(61);
        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);

        seconds(2);
        assertThat(body.struck).isZero();
        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
        seconds(1);
        assertThat(body.struck).isEqualTo(0.25);

        seconds(4);
        assertThat(body.struck).isEqualTo(0.25);
    }

    @Test
    void aSpotFarFromThePlayerDoesNotHurt() {
        roll = 0.99;

        seconds(80);

        assertThat(body.shown).contains(LivingBody.Sign.STRIKE);
        assertThat(body.struck).isZero();
    }

    @Test
    void theRoofAndTheRoomAreLookedAtWhenItHits() {
        seconds(61);
        body.openSky = false;
        seconds(3);
        assertThat(body.struck).isZero();

        body.openSky = true;
        seconds(10);
        double after = body.struck;
        assertThat(after).isPositive();
        fullRoom = true;
        seconds(20);
        assertThat(body.struck).isEqualTo(after);
    }

    @Test
    void theDeadAndTheProtectedAreLeftAloneAndStartOverAfterwards() {
        seconds(30);
        body.dead = true;
        seconds(40);
        assertThat(body.struck).isZero();

        body.dead = false;
        seconds(60);
        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player())).hasSize(2);

        body.canBeHurt = false;
        seconds(20);
        assertThat(body.struck).isZero();
    }

    @Test
    void comingBackStartsTheMinuteAgain() {
        seconds(50);
        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
        seconds(50);
        assertThat(body.struck).isZero();

        clock.now = clock.now.plusSeconds(10);
        seconds(50);
        assertThat(body.struck).isZero();
    }

    @Test
    void withHurtingOffOrOtherWeatherThereIsNoStrikeAndNoTalkOfDanger() {
        settings.weatherHurts = false;
        seconds(100);
        settings.weatherHurts = true;
        shown = Optional.empty();
        seconds(100);
        shown = Optional.of(PlanetWeather.AURORA);
        seconds(100);

        assertThat(messenger.sent).isEmpty();
        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();
    }

    @Test
    void aMarkedSpotDoesNotHitOnceTheWeatherIsGone() {
        seconds(61);
        shown = Optional.empty();
        seconds(5);
        shown = Optional.of(PlanetWeather.STORM);
        seconds(5);

        assertThat(body.struck).isZero();
    }

    @Test
    void anOldMarkDoesNotStrikeThePlayerWhoComesBack() {
        seconds(61);
        chance = 1;
        clock.now = clock.now.plusSeconds(100);

        seconds(70);

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
    }

    @Test
    void nothingStrikesAColumnThatIsNotLoaded() {
        body.loaded = false;

        seconds(100);

        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();
    }
}
