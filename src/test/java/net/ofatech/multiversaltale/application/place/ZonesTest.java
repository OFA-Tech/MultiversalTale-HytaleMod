package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.model.danger.Stage;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.DangerRatings;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;
import net.ofatech.multiversaltale.domain.ports.game.DangerWarnings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.ProgressSources;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.ZoneTables;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonSkyFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ZonesTest {

    private static final Spot IN = new Spot("test_space", 5, 5, 5);
    private static final Spot OUT = new Spot("test_space", 50, 5, 5);

    @TempDir
    Path folder;

    private final RecordingLog log = new RecordingLog();
    private final FakeClock clock = new FakeClock();
    private final FakeMessenger messenger = new FakeMessenger();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final DomainEventBus events = new DomainEventBus(log);
    private final FakeBody body = new FakeBody(IN);
    private final Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(space()), List.of()));
    private final Dangers registry = new Dangers(log);
    private final Map<String, Boolean> progress = new HashMap<>();
    private final List<String> asked = new ArrayList<>();
    private Consumer<LivingBody> turn;
    private long nanos;
    private Zones zones;
    private final Map<String, net.ofatech.multiversaltale.domain.model.danger.Zone> shared = new HashMap<>();
    private final Map<Danger, Stage> warned = new HashMap<>();
    private Runnable onAsked = () -> {};
    private boolean tableBroken;
    private double elsewhere;
    private Duration settle = Duration.ZERO;

    @Test
    void noOtherModAddsAZoneUnderOurId() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> net.ofatech.multiversaltale.fakes.NoZones.make().register("multiversaltale", 0, "{}"))
                .hasMessage("the mod id multiversaltale is ours");
    }

    @Test
    void aZoneActsInItsBoxAndOnItsEdgeButNotBeyond() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ""));

        assertThat(filling(IN)).isTrue();
        assertThat(filling(new Spot("test_space", 10.9, 10.9, 10.9))).isTrue();
        assertThat(filling(new Spot("test_space", 0, 0, 0))).isTrue();
        assertThat(filling(new Spot("test_space", 11, 5, 5))).isFalse();
        assertThat(filling(new Spot("test_space", -0.1, 5, 5))).isFalse();
        assertThat(filling(new Spot("default", 5, 5, 5))).isFalse();
    }

    @Test
    void zonesAndSourcesOfOneDangerAddUpToOneAtMost() {
        start();
        zones.register("mymod", 0, zone("mymod:a", "").replace("\"strength\":1", "\"strength\":0.25"));
        assertThat(secondsToFirstSign()).isGreaterThan(0);
        double one = level();

        zones.register("mymod", 0, zone("mymod:b", "").replace("\"strength\":1", "\"strength\":0.25"));
        seconds(1);
        double two = level() - one;
        zones.register("mymod", 0, zone("mymod:c", ""));
        double before = level();
        seconds(1);
        double capped = level() - before;

        assertThat(two).isGreaterThan(0);
        assertThat(capped).isCloseTo(two * 2, org.assertj.core.api.Assertions.within(1e-9));
    }

    @Test
    void leavingTakingOutAndReachingEndTheSameWay() {
        start();
        Subscription entry = zones.register("mymod", 0, zone("mymod:swamp", ",\"until\":\"boss\""));
        progress.put("boss", false);
        seconds(3);
        double full = level();

        progress.put("boss", true);
        seconds(1);
        assertThat(level()).isLessThan(full);

        progress.put("boss", false);
        seconds(3);
        full = level();
        entry.close();
        seconds(1);
        assertThat(level()).isLessThan(full);
        double hurt = body.harm.getOrDefault(Danger.RADIATION, 0.0);
        seconds(5);
        assertThat(body.harm.getOrDefault(Danger.RADIATION, 0.0)).isEqualTo(hurt);
    }

    @Test
    void aChangedZoneChangesForSomebodyStandingInIt() throws IOException {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ""));
        seconds(2);
        double full = level();

        file("{\"id\":\"mymod:swamp\",\"area\":{\"from\":[20,0,0],\"to\":[30,10,10]}}");
        zones.reload();
        seconds(1);
        assertThat(level()).isLessThan(full);

        file("{\"id\":\"mymod:swamp\",\"enabled\":false}");
        zones.reload();
        assertThat(filling(IN)).isFalse();
    }

    @Test
    void anAdminsFileChangesAModsZoneOfTheSameId() throws IOException {
        file("{\"id\":\"mymod:swamp\",\"area\":{\"from\":[40,0,0],\"to\":[60,10,10]}}");
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ""));

        assertThat(filling(OUT)).isTrue();
        assertThat(filling(IN)).isFalse();
    }

    @Test
    void anAdminsFileAloneIsAZone() throws IOException {
        file(zone("admin:swamp", ""));
        start();

        assertThat(filling(IN)).isTrue();
    }

    @Test
    void nobodyToAnswerMeansNothingAndAdminsSeeWhy() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"until\":\"boss\""));

        assertThat(filling(IN)).isFalse();
        assertThat(zones.problems()).extracting(PlaceCatalog.Problem::reason).anyMatch(why -> why.contains("boss"));

        progress.put("boss", false);
        assertThat(filling(IN)).isTrue();
        assertThat(zones.problems()).isEmpty();
    }

    @Test
    void anUnknownPlaceOrDangerSwitchesOffThatZoneOnly() {
        start();
        zones.register("mymod", 0, zone("mymod:place", "").replace("test:space", "test:nowhere"));
        zones.register("mymod", 0, zone("mymod:danger", "").replace("multiversaltale:radiation", "mymod:none"));
        zones.register("mymod", 0, zone("mymod:fine", ""));

        assertThat(filling(IN)).isTrue();
        assertThat(zones.problems())
                .extracting(PlaceCatalog.Problem::file)
                .containsExactlyInAnyOrder("zone mymod:danger", "zone mymod:place");
    }

    @Test
    void aBiomeZoneActsOnlyWhereHytaleTellsThatBiome() {
        start();
        zones.register("mymod", 0, biomeZone());

        assertThat(filling(IN)).isFalse();
        assertThat(zones.problems()).extracting(PlaceCatalog.Problem::reason).anyMatch(why -> why.contains("biome"));

        body.biome = "Plains";
        assertThat(filling(IN)).isFalse();
        body.biome = "Swamp";
        assertThat(filling(IN)).isTrue();
        assertThat(zones.problems()).isEmpty();
    }

    @Test
    void theMainWorldCanHaveZonesToo() {
        start();
        zones.register("mymod", 0, zone("mymod:home", "").replace("test:space", "multiversaltale:earth"));

        assertThat(filling(new Spot("default", 5, 5, 5))).isTrue();
        assertThat(filling(IN)).isFalse();
        assertThat(zones.problems()).isEmpty();
    }

    @Test
    void aSuitThatStopsTheDangerKeepsTheHintAway() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"hint\":\"kill.it\""));
        body.suit = Optional.of(new Suit(Map.of(Danger.RADIATION.id(), 1.0), 600, 600, false));
        seconds(3);

        assertThat(messenger.textsTo(body.player())).isEmpty();
        // Nothing another mod says could bring it back.
        assertThat(ratingsAsked).isEmpty();
    }

    @Test
    void afterDyingOrRejoiningTheHintComesAgain() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"hint\":\"kill.it\""));
        seconds(2);
        body.dead = true;
        seconds(1);
        body.dead = false;
        seconds(70);
        assertThat(messenger.textsTo(body.player())).hasSize(2);

        events.publish(new PlayerLeft(new PlayerInfo(body.player(), "Ana")));
        events.publish(new PlayerJoined(new PlayerInfo(body.player(), "Ana")));
        seconds(2);
        assertThat(messenger.textsTo(body.player())).hasSize(3);
    }

    @Test
    void airAndBadStrengthsAreRefused() {
        start();
        for (String bad : List.of(
                zone("mymod:a", "").replace("radiation", "air"),
                zone("mymod:a", "").replace("\"strength\":1", "\"strength\":0"),
                zone("mymod:a", "").replace("\"strength\":1", "\"strength\":1.1"),
                zone("mymod:a", "").replace("\"from\":[0,0,0],", ""),
                zone("mymod:a", ",\"enabled\":false"))) {
            assertThatThrownBy(() -> zones.register("mymod", 0, bad)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void nothingForSixtySecondsAfterARespawn() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ""));
        body.dead = true;
        seconds(1);
        body.dead = false;

        seconds(59);
        assertThat(level()).isZero();
        seconds(3);
        assertThat(level()).isPositive();
    }

    @Test
    void aDangerThatIsOffOrKeptOutIsNotAskedAbout() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"until\":\"boss\",\"hint\":\"kill.it\""));
        settings.speed(Danger.RADIATION, 0);
        settings.speed(Danger.HEAT, 1);
        seconds(5);

        assertThat(asked).isEmpty();
        assertThat(messenger.textsTo(body.player())).isEmpty();
    }

    @Test
    void theHintShowsOnEnteringWhenTheZoneActsAndNotAlongTheBorder() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"until\":\"boss\",\"hint\":\"kill.it\""));
        progress.put("boss", false);

        seconds(1);
        body.head = OUT;
        seconds(1);
        body.head = IN;
        seconds(1);
        assertThat(messenger.textsTo(body.player())).containsExactly("text:kill.it");
        seconds(20);
        assertThat(messenger.textsTo(body.player())).as("once while standing").hasSize(1);

        body.head = OUT;
        seconds(1);
        body.head = IN;
        seconds(1);
        assertThat(messenger.textsTo(body.player())).hasSize(2);

        progress.put("boss", true);
        body.head = OUT;
        clock.now = clock.now.plusSeconds(5);
        seconds(1);
        body.head = IN;
        seconds(1);
        assertThat(messenger.textsTo(body.player())).hasSize(2);
    }

    @Test
    void aReasonStaysOverAReloadUntilTheZoneChanges() throws IOException {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"until\":\"boss\""));
        zones.register("mymod", 0, biomeZone().replace("mymod:swamp", "mymod:marsh"));
        seconds(1);

        zones.reload();
        assertThat(zones.problems())
                .extracting(PlaceCatalog.Problem::file)
                .containsExactlyInAnyOrder("zone mymod:marsh", "zone mymod:swamp");

        file("{\"id\":\"mymod:swamp\",\"until\":null}");
        Files.writeString(
                folder.resolve("zones").resolve("marsh.json"),
                "{\"id\":\"mymod:marsh\",\"area\":{\"from\":[0,0,0],\"to\":[10,10,10]}}");
        zones.reload();
        assertThat(zones.problems()).isEmpty();
    }

    @Test
    void oneNameIsAskedOncePerPlayerAndTurnAndSoIsTheSuit() {
        start();
        for (String id : List.of("mymod:a", "mymod:b", "mymod:c")) {
            zones.register("mymod", 0, zone(id, ",\"until\":\"boss\",\"hint\":\"kill.it\""));
        }
        progress.put("boss", false);

        seconds(1);

        assertThat(asked).containsExactly("boss");
        assertThat(body.suitsAsked).isEqualTo(1);
    }

    @Test
    void aZoneTakenOutOfTheSharedTableBehindOurBackStopsWithinASecond() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ""));
        assertThat(filling(IN)).isTrue();

        shared.clear();

        assertThat(filling(IN)).isFalse();
    }

    @Test
    void afterCreativeOrEveryDangerOffTheHintComesAgain() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"hint\":\"kill.it\""));
        seconds(1);
        body.canBeHurt = false;
        seconds(10);
        assertThat(level()).isZero();
        body.canBeHurt = true;
        seconds(1);
        assertThat(messenger.textsTo(body.player())).hasSize(2);

        settings.speed(Danger.RADIATION, 0);
        Danger.OURS.forEach(danger -> settings.speed(danger, 0));
        seconds(10);
        settings.speed(Danger.RADIATION, 1);
        seconds(1);
        assertThat(messenger.textsTo(body.player())).hasSize(3);
    }

    @Test
    void aLeaveWhileTheZonesAreReadKeepsNothingOfThatVisit() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"until\":\"boss\",\"hint\":\"kill.it\""));
        progress.put("boss", false);
        PlayerInfo ana = new PlayerInfo(body.player(), "Ana");
        onAsked = () -> events.publish(new PlayerLeft(ana));
        seconds(1);
        onAsked = () -> {};
        int before = messenger.textsTo(body.player()).size();

        events.publish(new PlayerJoined(ana));
        seconds(1);

        assertThat(messenger.textsTo(body.player())).hasSize(before + 1);
    }

    @Test
    void aBrokenTableStopsTheZonesButNoOtherDanger() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ""));
        tableBroken = true;
        elsewhere = 1;

        assertThat(filling(IN)).isTrue();
    }

    @Test
    void aBlankBiomeNameIsNone() {
        start();
        zones.register("mymod", 0, biomeZone());
        body.biome = "  ";

        assertThat(filling(IN)).isFalse();
        assertThat(zones.problems()).extracting(PlaceCatalog.Problem::reason).anyMatch(why -> why.contains("biome"));
    }

    @Test
    void problemsAreTheOnesOfTheLastReload() throws IOException {
        start();
        file("not json");
        assertThat(zones.problems()).isEmpty();

        zones.reload();
        assertThat(zones.problems()).hasSize(1);
    }

    @Test
    void theCornersMayBeGivenInAnyOrderAndBeNegative() {
        start();
        zones.register(
                "mymod", 0, zone("mymod:swamp", "").replace("[0,0,0],\"to\":[10,10,10]", "[4,2,-3],\"to\":[-5,-8,-9]"));

        assertThat(filling(new Spot("test_space", -5, -8, -9))).isTrue();
        assertThat(filling(new Spot("test_space", 4.9, 2.9, -2.1))).isTrue();
        assertThat(filling(new Spot("test_space", -5.1, 0, -5))).isFalse();
        assertThat(filling(new Spot("test_space", 0, 0, -2))).isFalse();
    }

    @Test
    void aRefusalNamesItsFieldAlsoForNumbersThatAreNoNumbers() {
        start();
        for (String number : List.of("NaN", "1e999")) {
            assertThatThrownBy(() -> zones.register(
                            "mymod", 0, zone("mymod:a", "").replace("\"strength\":1", "\"strength\":" + number)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("strength");
            assertThatThrownBy(() ->
                            zones.register("mymod", 0, zone("mymod:a", "").replace("[0,0,0]", "[" + number + ",0,0]")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("area.from");
        }
    }

    @Test
    void aZoneAndASourceAboveOneFillNoFasterThanOne() {
        start();
        elsewhere = 5;
        seconds(2);
        double one = level();
        seconds(1);
        double step = level() - one;

        zones.register("mymod", 0, zone("mymod:swamp", ""));
        double before = level();
        seconds(1);

        assertThat(level() - before).isCloseTo(step, org.assertj.core.api.Assertions.within(1e-9));
    }

    @Test
    void theEndOfAZoneStopsItsDangersEffectsAndLeavesTheOthers() {
        start();
        settings.speed(Danger.COLD, 1);
        Subscription radiation = zones.register("mymod", 0, zone("mymod:rad", ""));
        zones.register("mymod", 0, zone("mymod:cold", "").replace("radiation", "cold"));
        seconds(700);
        assertThat(body.afflictions).contains(Affliction.SLOWED, Affliction.NOT_HEALING);

        radiation.close();
        seconds(1);

        assertThat(body.afflictions).contains(Affliction.SLOWED).doesNotContain(Affliction.NOT_HEALING);
        assertThat(warned.get(Danger.RADIATION)).isNotEqualTo(Stage.HARM);
        assertThat(warned.get(Danger.COLD)).isEqualTo(Stage.HARM);
    }

    @Test
    void aKeptOutPlayerGetsNothingFromAZoneOfADangerThatRoomsStop() {
        settle = Duration.ofHours(1);
        start();
        settings.speed(Danger.COLD, 1);
        zones.register("mymod", 0, zone("mymod:cold", ",\"hint\":\"kill.it\"").replace("radiation", "cold"));
        seconds(5);

        assertThat(module.now(body.player())).doesNotContainKey(Danger.COLD.id());
        assertThat(messenger.textsTo(body.player())).isEmpty();
    }

    @Test
    void aSuitThatCoversHalfLetsTheZoneFillHalfAsFast() {
        start();
        zones.register("mymod", 0, zone("mymod:swamp", ",\"hint\":\"kill.it\""));
        seconds(2);
        double one = level();
        seconds(1);
        double bare = level() - one;

        body.suit = Optional.of(new Suit(Map.of(Danger.RADIATION.id(), 0.5), 600, 600, false));
        double before = level();
        seconds(1);

        assertThat(level() - before).isCloseTo(bare / 2, org.assertj.core.api.Assertions.within(1e-9));
        assertThat(messenger.textsTo(body.player())).hasSize(1);
    }

    @Test
    void aSourceThatFailsOrNoLongerAnswersLeavesTheOtherZonesWorking() {
        start();
        zones.register("mymod", 0, zone("mymod:throws", ",\"until\":\"bad\""));
        zones.register("mymod", 0, zone("mymod:silent", ",\"until\":\"slow\""));
        zones.register("mymod", 0, zone("mymod:works", ",\"until\":\"boss\""));
        progress.put("boss", false);
        onAsked = () -> {
            if (asked.getLast().equals("bad")) {
                throw new AssertionError("broken mod");
            }
        };

        assertThat(filling(IN)).isTrue();
        assertThat(zones.problems()).extracting(PlaceCatalog.Problem::file).containsExactly("zone mymod:silent");
    }

    /** Nothing harmful by itself, so only the zones fill the meter. */
    private static PlaceSheet space() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "test:space",
                "name",
                "none",
                "weather",
                unknown,
                unknown,
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                true,
                List.of());
    }

    private static String zone(String id, String more) {
        return "{\"id\":\"" + id + "\",\"place\":\"test:space\",\"area\":{\"from\":[0,0,0],\"to\":[10,10,10]},"
                + "\"danger\":\"multiversaltale:radiation\",\"strength\":1" + more + "}";
    }

    private static String biomeZone() {
        return zone("mymod:swamp", "").replace("\"from\":[0,0,0],\"to\":[10,10,10]", "\"biomes\":[\"Swamp\"]");
    }

    private void file(String json) throws IOException {
        Files.createDirectories(folder.resolve("zones"));
        Files.writeString(folder.resolve("zones").resolve("test.zone.json"), json);
    }

    private double level() {
        var now = module.now(body.player()).get(Danger.RADIATION.id());
        return now == null ? 0 : now.level();
    }

    private int secondsToFirstSign() {
        seconds(1);
        return level() > 0 ? 1 : 0;
    }

    /** Whether the meter rises in a second at this spot. */
    private boolean filling(Spot spot) {
        body.head = spot;
        seconds(1);
        double before = level();
        seconds(1);
        return level() > before;
    }

    private void seconds(int count) {
        for (int i = 0; i < count; i++) {
            nanos += 1_000_000_000L;
            clock.now = clock.now.plusSeconds(1);
            turn.accept(body);
        }
    }

    private DangerModule module;
    private final Map<String, Rating> rated = new HashMap<>();
    private final Map<String, Double> told = new HashMap<>();
    private final List<String> ratingsAsked = new ArrayList<>();

    @Test
    void anAnswerThatIsASecondLateIsNotLoggedAndOneThatStaysAwayIs() {
        start();
        zones.register("mymod", 0, zone("mymod:a", ",\"until\":\"boss\""));
        body.head = IN;

        seconds(1);
        progress.put("boss", false);
        seconds(5);
        assertThat(log.lines).noneMatch(line -> line.contains("nobody answers"));

        progress.remove("boss");
        seconds(1);
        assertThat(zones.problems()).isNotEmpty();
        seconds(2);
        assertThat(log.lines)
                .filteredOn(line -> line.contains("nobody answers"))
                .hasSize(1);
    }

    @Test
    void aRatingSetsHowFastTheMeterFillsAndOnlyDangersThatReachThePlayerAreAskedAbout() {
        start();
        elsewhere = 1;
        body.head = OUT;
        seconds(2);
        double normal = level();
        seconds(1);
        double step = level() - normal;

        for (var expected : Map.of(Rating.IMMUNE, 0.0, Rating.RESISTANT, 0.5, Rating.WEAK, 2.0, Rating.STRONGER, 0.0)
                .entrySet()) {
            rated.put(Danger.RADIATION.id(), expected.getKey());
            double before = level();
            seconds(1);
            double filled = level() - before;
            if (expected.getValue() > 0) {
                assertThat(filled).isCloseTo(step * expected.getValue(), within(1e-9));
            } else {
                assertThat(filled).isLessThanOrEqualTo(0);
            }
        }
        assertThat(ratingsAsked).containsOnly(Danger.RADIATION.id());
    }

    @Test
    void whoIsStrongerIsToldHowStrongTheDangerIsOnThemWithTheirZones() {
        start();
        rated.put(Danger.RADIATION.id(), Rating.STRONGER);
        zones.register(
                "mymod", 0, zone("mymod:a", ",\"hint\":\"hint.a\"").replace("\"strength\":1", "\"strength\":0.25"));
        elsewhere = 0.5;
        body.head = IN;

        seconds(1);

        assertThat(told).containsExactly(Map.entry(Danger.RADIATION.id(), 0.75));
        assertThat(level()).isZero();
        assertThat(messenger.sent).isNotEmpty();
    }

    @Test
    void nobodyIsToldWithoutBeingStrongerAndAnImmunePlayerGetsNoZoneHint() {
        start();
        rated.put(Danger.RADIATION.id(), Rating.IMMUNE);
        zones.register("mymod", 0, zone("mymod:a", ",\"hint\":\"hint.a\""));
        body.head = IN;

        seconds(2);

        assertThat(told).isEmpty();
        assertThat(messenger.sent).isEmpty();
    }

    private void start() {
        zones = new Zones(
                log,
                clock,
                new JsonSkyFiles(folder, log),
                places,
                registry,
                (player, key) -> "text:" + key,
                messenger,
                new FakeSkyWorlds());
        places.reload();
        module = new DangerModule(
                new PlaceExposure(
                        places,
                        new PlaceAir(places, new Rooms(places, clock, Runnable::run), new Arrivals(clock, settle))),
                everySecond -> turn = everySecond,
                registry,
                zones,
                events,
                () -> nanos);
        settings.speed(Danger.RADIATION, 1);
        ProgressSources sources = (name, player) -> {
            asked.add(name);
            onAsked.run();
            return Optional.ofNullable(progress.get(name));
        };
        var table = AddonDangerTest.table(shared, net.ofatech.multiversaltale.domain.model.danger.Zone::id);
        ZoneTables tables = () -> new EntryTable<>() {
            @Override
            public Subscription put(
                    String modId, int priority, net.ofatech.multiversaltale.domain.model.danger.Zone entry) {
                return table.put(modId, priority, entry);
            }

            @Override
            public java.util.Collection<net.ofatech.multiversaltale.domain.model.danger.Zone> all() {
                if (tableBroken) {
                    throw new IllegalStateException("broken table");
                }
                return table.all();
            }
        };
        DangerSources others = (danger, player, spot) ->
                elsewhere > 0 && danger.equals(Danger.RADIATION.id()) ? List.of(elsewhere) : List.of();
        DangerWarnings warnings = (player, danger, stage) -> warned.put(danger, stage);
        DangerRatings ratings = new DangerRatings() {
            @Override
            public Rating rating(PlayerId player, String danger) {
                ratingsAsked.add(danger);
                return rated.getOrDefault(danger, Rating.NORMAL);
            }

            @Override
            public void exposed(PlayerId player, String danger, double strength) {
                told.put(danger, strength);
            }
        };
        Map<Class<?>, Object> offered = Map.of(
                DangerRatings.class,
                ratings,
                PlaceSettings.class,
                settings,
                ProgressSources.class,
                sources,
                ZoneTables.class,
                tables,
                DangerSources.class,
                others,
                DangerWarnings.class,
                warnings);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(offered.get(capability)).map(capability::cast);
            }
        };
        ModuleContext context = new ModuleContext(capabilities, null, events, null, log);
        module.setup(context);
        module.start(context);
        events.publish(new ServerStarted());
    }
}
