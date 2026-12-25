package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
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
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
    private Places places;

    @TempDir
    private Path folder;

    @BeforeEach
    void start() {
        settings.weatherHurts = true;
        places = Places.withoutOwners(() -> new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load());
        StormModule module = new StormModule(
                world -> shown,
                places,
                (player, head) -> fullRoom,
                messenger,
                (player, key) -> key,
                clock,
                turns::add,
                this::random);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> type) {
                Object found = type == PlaceSettings.class ? settings : null;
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
        seconds(count, body);
    }

    private void seconds(int count, FakeBody who) {
        for (int i = 0; i < count; i++) {
            clock.now = clock.now.plusSeconds(1);
            draws = 0;
            turns.forEach(turn -> turn.accept(who));
        }
    }

    private void move(double x, double y) {
        Spot head = body.head;
        body.head = new Spot(head.world(), head.x() + x, head.y() + y, head.z());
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

    @Test
    void aMarkThatCouldNotBeShownNeverHits() {
        body.canShow = false;
        seconds(61);
        body.canShow = true;
        chance = 1;
        seconds(10);

        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();
    }

    @Test
    void aMarkThatFailedToShowNeverHits() {
        seconds(60);
        body.showBroken = new IllegalStateException("no particles");
        assertThatThrownBy(() -> seconds(1)).isSameAs(body.showBroken);
        body.showBroken = null;
        chance = 1;
        seconds(10);

        assertThat(body.shown).isEmpty();
        assertThat(body.struck).isZero();
    }

    @ParameterizedTest
    @CsvSource({"100, 0", "-26, 0", "0, 26"})
    void whoJumpsFartherThanAnyoneMovesGetsTheWholeWarningAgain(double sideways, double up) {
        seconds(61);
        move(sideways, up);
        seconds(59);

        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @Test
    void fallingAndFastMountsAreNoJump() {
        for (int i = 0; i < 20; i++) {
            move(14, i < 10 ? -90 : 0);
            seconds(1);
        }
        // A late turn: twice the way in twice the time.
        clock.now = clock.now.plusSeconds(1);
        move(48, 0);
        seconds(1);
        // Two turns close together still allow a whole second's way.
        clock.now = clock.now.plusMillis(100);
        move(14, 0);
        turns.forEach(turn -> turn.accept(body));

        assertThat(messenger.textsTo(body.player())).hasSize(1);
    }

    @Test
    void aLaterPlayerIsNotHitByTheOldMarkOfAnother() {
        seconds(61);
        chance = 1;
        clock.now = clock.now.plusSeconds(30);
        FakeBody later = new FakeBody(new Spot("default", 0, 70, 0));
        body.shown.clear();

        seconds(70, later);

        assertThat(later.shown).isEmpty();
        assertThat(later.struck).isZero();
    }

    @Test
    void hurtingSwitchedOffTakesTheWaitingMarkAway() {
        seconds(61);
        settings.weatherHurts = false;
        seconds(5);
        settings.weatherHurts = true;
        seconds(10);

        assertThat(body.struck).isZero();
    }

    @Test
    void theStormEndingTakesTheWaitingMarkAway() {
        seconds(61);
        shown = Optional.empty();
        seconds(30);

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
        assertThat(body.struck).isZero();
    }

    @Test
    void anotherWorldStartsTheMinuteAgain() {
        seconds(61);
        body.head = new Spot("elsewhere", 0, 70, 0);
        seconds(59);

        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @ParameterizedTest
    @CsvSource({"3, 0.14, true", "3, 0.16, false", "0.1, 0.004, true", "0.1, 0.006, false"})
    void theSheetsStrengthSaysHowOftenASpotIsMarked(double strength, double draw, boolean marks) throws IOException {
        Files.writeString(folder.resolve("moon.json"), """
                { "planetWeather": [ { "kind": "multiversaltale:storm", "everyDays": 20, "strength": %s } ] }
                """.formatted(strength));
        places.reload();
        String moon = places.all().stream()
                .filter(place -> !place.planetWeather().isEmpty())
                .findFirst()
                .orElseThrow()
                .worldName();
        body.head = new Spot(moon, 0, 70, 0);
        chance = draw;

        seconds(61);

        assertThat(body.shown.contains(LivingBody.Sign.MARK)).isEqualTo(marks);
    }

    @Test
    void meteorsFallWithoutHarmOrWarningWhileHurtingIsOff() {
        settings.weatherHurts = false;
        shown = Optional.of(PlanetWeather.METEORS);
        roll = 0;

        seconds(5);
        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR);
        move(24, 0);
        seconds(1);

        assertThat(body.shown).contains(LivingBody.Sign.CRASH);
        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player())).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"0, 3.9, true", "0, 4.1, false", "0.99999, 3.9, true"})
    void aMeteorCrashesFarOffFiveSecondsAfterItsMarkAndHurtsWithinFour(double draw, double beside, boolean hurts) {
        shown = Optional.of(PlanetWeather.METEORS);
        roll = draw;
        seconds(60);
        assertThat(messenger.textsTo(body.player())).containsExactly("multiversaltale.sky.meteors.danger");
        assertThat(body.shown).isEmpty();
        seconds(1);
        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR);
        chance = 1;

        // 24 blocks away at the least and 64 at the most; walked, not jumped.
        double way = 24 + draw * 40 - beside;
        for (int i = 0; i < 4; i++) {
            move(Math.cos(draw * 2 * Math.PI) * way / 4, 0);
            seconds(1);
        }
        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR);
        seconds(1);

        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR, LivingBody.Sign.CRASH);
        assertThat(body.struck).isEqualTo(hurts ? 0.25 : 0);
        assertThat(body.struckBy).isEqualTo(hurts ? "multiversaltale.death.meteor" : null);
    }

    @Test
    void aMeteorThatCouldNotBeShownNeverCrashes() {
        shown = Optional.of(PlanetWeather.METEORS);
        body.canShow = false;
        seconds(61);
        body.canShow = true;
        chance = 1;
        seconds(10);

        assertThat(body.shown).isEmpty();
    }

    @Test
    void theMarkOfAStormNeverStrikesAsAMeteor() {
        seconds(61);
        shown = Optional.of(PlanetWeather.METEORS);
        chance = 1;
        seconds(70);

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
        assertThat(body.struck).isZero();
        assertThat(messenger.textsTo(body.player()))
                .containsExactly("multiversaltale.sky.storm.danger", "multiversaltale.sky.meteors.danger");
    }

    @Test
    void whoCannotBeHurtStillSeesMeteorsAndIsWarnedAfterwards() {
        shown = Optional.of(PlanetWeather.METEORS);
        roll = 0;
        body.canBeHurt = false;
        seconds(2);
        assertThat(body.shown).containsExactly(LivingBody.Sign.METEOR);
        assertThat(messenger.textsTo(body.player())).isEmpty();

        body.canBeHurt = true;
        seconds(1);

        assertThat(messenger.textsTo(body.player())).containsExactly("multiversaltale.sky.meteors.danger");
    }

    @ParameterizedTest
    @CsvSource({"0.14, true", "0.16, false"})
    void meteorsTakeTheirOwnStrengthFromTheSheet(double draw, boolean marks) throws IOException {
        Files.writeString(folder.resolve("moon.json"), """
                { "planetWeather": [ { "kind": "multiversaltale:storm", "everyDays": 20, "strength": 0.1 },
                  { "kind": "multiversaltale:meteors", "everyDays": 20, "strength": 3 } ] }
                """);
        places.reload();
        String moon = places.all().stream()
                .filter(place -> !place.planetWeather().isEmpty())
                .findFirst()
                .orElseThrow()
                .worldName();
        body.head = new Spot(moon, 0, 70, 0);
        shown = Optional.of(PlanetWeather.METEORS);
        chance = draw;

        seconds(61);

        assertThat(body.shown.contains(LivingBody.Sign.METEOR)).isEqualTo(marks);
    }

    @Test
    void whoBecomesHurtableAgainUnderMeteorsGetsAFreshMinute() {
        shown = Optional.of(PlanetWeather.METEORS);
        seconds(2);
        body.canBeHurt = false;
        seconds(2);
        body.canBeHurt = true;
        seconds(1);

        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @Test
    void aLightningMarkNeverCrashesAsAMeteorWhenHurtingIsSwitchedOff() {
        seconds(61);
        chance = 1;
        settings.weatherHurts = false;
        shown = Optional.of(PlanetWeather.METEORS);
        seconds(4);

        assertThat(body.shown).containsExactly(LivingBody.Sign.MARK);
    }

    @ParameterizedTest
    @CsvSource({"25, 0, true", "24.9, 0, false", "0, 25, true", "20, 15, true", "18, 12, false", "18, -300, false"})
    void aTeleportIsAWayOf25BlocksOrMoreInASecondWithoutTheFall(double aside, double up, boolean again) {
        seconds(2);
        move(aside, up);
        seconds(1);

        assertThat(messenger.textsTo(body.player())).hasSize(again ? 2 : 1);
    }
}
