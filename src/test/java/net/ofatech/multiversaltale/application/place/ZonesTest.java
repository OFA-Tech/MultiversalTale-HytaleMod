package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.event.PlayerJoined;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.ProgressSources;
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
        seconds(20);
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
        body.suit = Optional.of(new Suit(Map.of(Danger.RADIATION, 1.0), 600));
        seconds(3);

        assertThat(messenger.textsTo(body.player())).isEmpty();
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
                new PlaceExposure(places, SettledAir.of(places)),
                everySecond -> turn = everySecond,
                registry,
                zones,
                events,
                () -> nanos);
        settings.speed(Danger.RADIATION, 1);
        ProgressSources sources = (name, player) -> {
            asked.add(name);
            return Optional.ofNullable(progress.get(name));
        };
        Map<Class<?>, Object> offered =
                Map.of(PlaceSettings.class, settings, ProgressSources.class, sources, ZoneTables.class, (ZoneTables)
                        () -> AddonDangerTest.table(
                                new HashMap<>(), net.ofatech.multiversaltale.domain.model.danger.Zone::id));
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
