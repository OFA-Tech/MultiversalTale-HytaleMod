package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.api.RealmsApi.Entered;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.ghost.GhostModule;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.application.sky.SkyEntries;
import net.ofatech.multiversaltale.application.sky.SkyPanel;
import net.ofatech.multiversaltale.application.sky.SkyRunner;
import net.ofatech.multiversaltale.application.sky.SkySettings;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.place.Realm.Channel;
import net.ofatech.multiversaltale.domain.model.place.Realm.Crossing;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.Orbit;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyModel;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.model.space.EmergencyCall;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSender;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.CallDisplay;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.DangerRatings;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.Groups;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.PlacesScreen;
import net.ofatech.multiversaltale.domain.ports.game.RadiationPace;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;
import net.ofatech.multiversaltale.domain.ports.place.ReturnStore;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakeBody;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakeFloatingBody;
import net.ofatech.multiversaltale.fakes.FakeMessenger;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.FakePlayerData;
import net.ofatech.multiversaltale.fakes.FakeRealmPortals;
import net.ofatech.multiversaltale.fakes.FakeScheduler;
import net.ofatech.multiversaltale.fakes.FakeSkyFiles;
import net.ofatech.multiversaltale.fakes.FakeSkyWorlds;
import net.ofatech.multiversaltale.fakes.FakeWorldClocks;
import net.ofatech.multiversaltale.fakes.Lang;
import net.ofatech.multiversaltale.fakes.NoMovers;
import net.ofatech.multiversaltale.fakes.NoZones;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonStationStore;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import net.ofatech.multiversaltale.infrastructure.space.OneWorldLayouts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** The Places page and /places, with the real English texts. */
class PlacesModuleTest {

    private final java.util.Map<String, Rating> ratings = new java.util.HashMap<>();

    private static final Map<String, String> ENGLISH = Lang.read("en-US");
    private static final String MOON = "multiversaltale:moon";
    private static final String SPACE = "multiversaltale:open_space";
    private static final String QUIET_HOLLOW = "multiversaltale:quiet_hollow";
    private static final String QUIET_HOLLOW_WORLD = "multiversaltale_quiet_hollow";
    private static final String OTHER_MARS = "multiversaltale:other_mars";
    private static final String OTHER_MARS_WORLD = "multiversaltale_other_mars";
    private static final String OTHER_UNIVERSE = "multiversaltale:other_universe";
    private static final String MARS = "multiversaltale:mars";
    private static final Spot HOME = new Spot("default", 1, 64, 2);
    private static final String TRAVEL = "ofatech.multiversaltale.travel";
    private static final String RELOAD = "ofatech.multiversaltale.reload";

    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final FakeClock clock = new FakeClock();
    private final FakeMessenger messenger = new FakeMessenger();
    private final FakeBody ana = new FakeBody(HOME);
    private final FakeBody friend = new FakeBody(HOME);
    private final PlayerId player = ana.player();
    private final FakeFloatingBody floater = new FakeFloatingBody(player);
    private final List<Consumer<LivingBody>> turns = new ArrayList<>();
    private final Set<String> rights = new HashSet<>(Set.of(TRAVEL, RELOAD));
    private final Map<PlayerId, Spot> points = new HashMap<>();
    private final List<PlayerId> called = new ArrayList<>();
    private final List<PlacesScreen> opened = new ArrayList<>();
    private final List<PlayerId> spaceOpened = new ArrayList<>();
    private final List<net.ofatech.multiversaltale.domain.ports.game.SpaceScreen> spaceScreens = new ArrayList<>();
    private final FakePlayerData data = new FakePlayerData();
    private final FakeSkyFiles skyFiles = new FakeSkyFiles();
    private final FakeWorldClocks skyClocks = new FakeWorldClocks();
    private SpaceAreas areas;
    private final net.ofatech.multiversaltale.fakes.FakePlayerKeep keep =
            new net.ofatech.multiversaltale.fakes.FakePlayerKeep();
    private RealmModule realms;
    private Places placeRegistry;
    private RealmCommand realmCommand;
    private final net.ofatech.multiversaltale.fakes.FakeRealmViews views =
            new net.ofatech.multiversaltale.fakes.FakeRealmViews();
    private java.util.function.Supplier<RealmModule> layers;
    private FakeScheduler fakeScheduler;
    private final FakeRealmPortals portals = new FakeRealmPortals();
    private boolean mayUseHere = true;
    private PlaceExposure exposure;

    @TempDir
    Path folder;

    private SkyRunner skyRunner;
    private SkyEntries skies;
    private ModuleContext context;
    private final Zones zones = NoZones.make();
    private DomainEventBus events;
    private double eyes;
    private SpaceCommand spaceCommand;
    private PlaceCatalog catalog = new PlaceCatalog(List.of(moon(), space()), List.of());
    private CompletableFuture<Void> opening = CompletableFuture.completedFuture(null);
    private Set<PlayerId> group = Set.of();
    private boolean fighting;
    private boolean allModsReported;
    private boolean moveFails;
    private boolean offline;
    private boolean returnWorldGone;
    private Movers.Rule placement;
    private Map<Class<?>, Object> offered = new HashMap<>();
    private boolean[] starting = new boolean[] {false};
    private Travel travel;
    private final List<Consumer<PlayerId>> revivals = new ArrayList<>();
    private final List<String> translated = new ArrayList<>();
    private Floating.Turn tick;
    private PlacesModule module;
    private JsonStationStore stationStore;
    private Stations stations;
    private final StationsTest.Claims stationClaims = new StationsTest.Claims();
    private Map<String, String> pageLanguage = ENGLISH;

    @Test
    void thePlacesPageShowsTheOwnersStationByName() {
        PlacesView before = page().view();
        station(1, "Aurora Dock", player);

        PlacesView after = page().view();
        assertThat(stationNames(after)).containsExactly("Aurora Dock");
        assertThat(after.buttons()).isEqualTo(before.buttons());
        assertThat(after.places()).isEqualTo(before.places());
    }

    @Test
    void thePlacesPageShowsTheTrustedMembersStation() {
        station(1, "Shared Dock", friend.player(), player);

        assertThat(stationNames(page().view())).containsExactly("Shared Dock");
    }

    @Test
    void thePlacesPageRevealsNothingToAStranger() {
        station(1, "Mine", player);
        PlacesView before = page().view();
        station(2, "Hidden Dock", friend.player());

        assertThat(page().view()).isEqualTo(before);
    }

    @Test
    void aRemovedStationMemberSeesNothingOnReopeningPlacesEvenIfTheClaimLags() {
        Station shared = station(1, "Shared Dock", friend.player(), player);
        PlacesScreen openPage = page();
        assertThat(stationNames(openPage.view())).containsExactly("Shared Dock");
        openPage.closed();
        stationClaims.trusts = ignored -> false;
        assertThat(stations.remove(friend.player(), shared.id(), player).isSuccess())
                .isTrue();
        assertThat(stations.behind(shared.id())).isTrue();

        assertThat(page().view().stations()).isEmpty();
    }

    @Test
    void closedStationsDoNotAppearOnThePlacesPage() {
        Station dock = station(1, "Closed Dock", player);
        assertThat(stations.close(player, dock.id()).isSuccess()).isTrue();
        station(2, "Open Dock", player);

        assertThat(stationNames(page().view())).containsExactly("Open Dock");
    }

    @Test
    void destroyedOrUnfinishedStationsDoNotAppearOnThePlacesPage() {
        Station lost = station(1, "Lost Dock", player);
        assertThat(stationNames(page().view())).containsExactly("Lost Dock");
        assertThat(stationStore.remove(lost.id())).isTrue();
        assertThat(stationStore.save(new Station(
                        "building", 2, "Unfinished Dock", player, Set.of(), Station.State.MAKING, "claim", MOON)))
                .isTrue();

        assertThat(page().view().stations()).isEmpty();
    }

    @Test
    void noStationsMeansNoStationsHeadingOnThePlacesPage() {
        assertThat(page().view().stations()).isEmpty();
    }

    @Test
    void thePlacesPageListsManyStationsWithoutCuttingOffTheList() {
        List<String> expected = new ArrayList<>();
        for (int spot = 1; spot <= 100; spot++) {
            String name = "Dock " + spot;
            station(spot, name, player);
            expected.add(name);
        }

        assertThat(stationNames(page().view())).containsExactlyElementsOf(expected);
    }

    @Test
    void thePlacesPageShowsOddStationNamesLiterally() {
        station(1, "<b>Órbita</b> {x} %place", player);

        assertThat(stationNames(page().view())).containsExactly("<b>Órbita</b> {x} %place");
    }

    @Test
    void thePlacesPageShortensOverlongSavedNamesWithoutSplittingUnicode() {
        String prefix = "a".repeat(31) + "🛰";
        station(1, prefix + "b".repeat(2_000), player);

        assertThat(stationNames(page().view())).containsExactly(prefix + "…");
    }

    @Test
    void thePlacesPageListsTwoStationsWithTheSameName() {
        station(1, "Twin Dock", player);
        station(2, "Twin Dock", friend.player(), player);

        assertThat(stationNames(page().view())).containsExactly("Twin Dock", "Twin Dock");
    }

    @Test
    void theAdminPlacesPageStillOnlyShowsOwnedAndSharedStations() {
        rights.add(Stations.ADMIN);
        station(1, "Admin Dock", player);
        station(2, "Shared Dock", friend.player(), player);
        station(3, "Private Dock", friend.player());

        assertThat(stationNames(page().view())).containsExactly("Admin Dock", "Shared Dock");
    }

    @ParameterizedTest
    @CsvSource({
        "en-US, Your space stations, Unnamed station",
        "es-ES, Tus estaciones espaciales, Estación sin nombre",
        "pt-BR, Suas estações espaciais, Estação sem nome"
    })
    void thePlacesPageLocalizesTheHeadingAndBlankStationNames(String locale, String heading, String unnamed) {
        pageLanguage = Lang.read(locale);
        station(1, "", player);
        station(2, " \t ", player);

        assertThat(page().view().stations()).contains(new PlacesView.StationList(heading, List.of(unnamed, unnamed)));
    }

    @Test
    void thePlacesPageListsStationsFromBeforeLinksWereSaved() throws Exception {
        Files.writeString(
                folder.resolve("stations.json"), """
                {"version":1,"nextSpot":2,"stations":[{
                  "id":"old","spot":1,"name":"Old Dock","owner":"%s","members":["%s"],"state":"OPEN","claim":"old-claim"
                }]}
                """.formatted(friend.player().value(), player.value()));
        start();

        assertThat(stationNames(page().view())).containsExactly("Old Dock");
    }

    @Test
    void thePlacesPageCanReadStationsOffTheWorldThread() throws Exception {
        station(1, "Aurora Dock", player);
        FutureTask<PlacesView> read = new FutureTask<>(() -> page().view());
        Thread.ofPlatform().daemon().start(read);

        assertThat(stationNames(read.get(5, TimeUnit.SECONDS))).containsExactly("Aurora Dock");
    }

    @Test
    void thePlacesPageCannotReadAnInvitationWhileItIsBeingRefused() throws Exception {
        Station dock = station(1, "Private Dock", friend.player());
        CountDownLatch changingClaim = new CountDownLatch(1);
        CompletableFuture<Boolean> answerClaim = new CompletableFuture<>();
        stationClaims.trusts = changed -> {
            if (!changed.members().contains(player)) {
                return true;
            }
            changingClaim.countDown();
            return answerClaim.join();
        };
        FutureTask<Boolean> invite = new FutureTask<>(
                () -> stations.invite(friend.player(), dock.id(), player).isSuccess());
        Thread.ofPlatform().daemon().start(invite);
        CountDownLatch readingPage = new CountDownLatch(1);
        FutureTask<PlacesView> read = new FutureTask<>(() -> {
            readingPage.countDown();
            return page().view();
        });
        try {
            assertThat(changingClaim.await(5, TimeUnit.SECONDS)).isTrue();
            Thread.ofPlatform().daemon().start(read);
            assertThat(readingPage.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> read.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
        } finally {
            answerClaim.complete(false);
        }

        assertThat(invite.get(5, TimeUnit.SECONDS)).isFalse();
        assertThat(read.get(5, TimeUnit.SECONDS).stations()).isEmpty();
    }

    private Station station(int spot, String name, PlayerId owner, PlayerId... members) {
        Station station = new Station(
                "dock-" + spot, spot, name, owner, Set.of(members), Station.State.OPEN, "claim-" + spot, MOON);
        assertThat(stationStore.save(station)).isTrue();
        return station;
    }

    private static List<String> stationNames(PlacesView view) {
        return view.stations().map(PlacesView.StationList::names).orElse(List.of());
    }

    private PlacesCommand command;

    @Test
    void theReasonOfAnotherModIsWhatThePlayerReads() throws InterruptedException {
        rights.add("ofatech.multiversaltale.travel");
        events.subscribe(net.ofatech.multiversaltale.domain.event.PlaceEntering.class, event -> event.cancel("Sealed"));

        settings.speed(Danger.AIR, 1);
        module.travelFor(player, "multiversaltale:moon").join();
        stepAwayAndBack();
        module.travelFor(player, "multiversaltale:moon").join();

        // The end is told by a callback of the question's thread.
        for (int i = 0; i < 500 && !messenger.sent.toString().contains("Sealed"); i++) {
            Thread.sleep(10);
        }
        assertThat(messenger.sent.toString()).contains("Sealed");
    }

    @Test
    void onlyAnAdminIsToldWhyAZoneIsOff() {
        zones.start(AddonDangerTest.table(new HashMap<>(), net.ofatech.multiversaltale.domain.model.danger.Zone::id));
        zones.register(
                "mymod",
                0,
                "{\"id\":\"mymod:lost\",\"place\":\"test:nowhere\",\"area\":{\"biomes\":[\"Swamp\"]},"
                        + "\"danger\":\"multiversaltale:radiation\",\"strength\":1}");

        assertThat(module.reload(player)).contains("mymod:lost");
        rights.remove(RELOAD);

        assertThat(module.reload(player)).doesNotContain("mymod:lost").doesNotContain("nowhere");
    }

    @Test
    void reloadSaysThatABiomeZoneFoundNoBiome() {
        zones.start(AddonDangerTest.table(new HashMap<>(), net.ofatech.multiversaltale.domain.model.danger.Zone::id));
        zones.register(
                "mymod",
                0,
                "{\"id\":\"mymod:marsh\",\"place\":\"multiversaltale:earth\",\"area\":{\"biomes\":[\"Swamp\"]},"
                        + "\"danger\":\"multiversaltale:radiation\",\"strength\":1}");
        zones.at(player, HOME, Optional::empty, danger -> true);

        assertThat(module.reload(player)).contains("mymod:marsh").contains("no biome");
    }

    @Test
    void theListFollowsWhatGoesAroundWhatNearestFirst() {
        catalog = new PlaceCatalog(
                List.of(moon(), space()),
                List.of(
                        body("test:sun", null, null),
                        body("test:mars", "test:sun", 228.0),
                        body("test:earth", "test:sun", 150.0),
                        body("test:lost", "test:sun", null),
                        body("multiversaltale:moon", "test:earth", 0.4)),
                List.of());
        page().act("reload");

        assertThat(page().view().places())
                .extracting(row -> row.depth() + " " + row.label())
                .containsExactly("0 sun", "1 earth", "2 Moon", "1 mars", "1 lost", "0 Open Space");
    }

    @Test
    void placesAreListedUnderWhatTheyAreInAtAnyDepth() {
        catalog = new PlaceCatalog(
                List.of(),
                List.of(
                        within("test:galaxy", null),
                        within("test:system", "test:galaxy"),
                        within("test:sun", "test:system"),
                        body("test:earth", "test:sun", 150.0),
                        within("test:pocket", "test:earth")),
                List.of());
        page().act("reload");

        assertThat(page().view().places())
                .extracting(row -> row.depth() + " " + row.label())
                .containsExactly("0 galaxy", "1 system", "2 sun", "3 earth", "4 pocket");
    }

    @Test
    void aGroupThatOnlyHoldsPlacesShowsNoFacts() {
        catalog = new PlaceCatalog(List.of(), List.of(within("test:galaxy", null)), List.of());
        page().act("reload");
        PlacesScreen page = page();
        page.act("choose:test:galaxy");

        assertThat(details(page).facts()).isEmpty();
        assertThat(status(page, "galaxy")).isEmpty();
    }

    private static SkyBody within(String id, String parent) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new SkyBody(
                id,
                id,
                unknown,
                unknown,
                Optional.empty(),
                Optional.empty(),
                Map.of(),
                SkyBody.Surface.UNKNOWN,
                Optional.ofNullable(parent));
    }

    @Test
    void orbitsThatGoInACircleStillGiveEveryBodyOneRow() {
        catalog = new PlaceCatalog(
                List.of(),
                List.of(body("test:a", "test:b", 1.0), body("test:b", "test:a", 1.0), body("test:c", "test:c", 1.0)),
                List.of());
        page().act("reload");

        assertThat(page().view().places())
                .extracting(PlacesView.Row::id)
                .containsExactlyInAnyOrder("test:a", "test:b", "test:c");
    }

    @Test
    void aLongChainStopsMovingRight() {
        List<SkyBody> chain = new ArrayList<>();
        for (int i = 1; i <= 9; i++) {
            chain.add(body("test:n" + i, i == 1 ? null : "test:n" + (i - 1), 1.0));
        }
        catalog = new PlaceCatalog(List.of(), chain, List.of());
        page().act("reload");

        assertThat(page().view().places()).extracting(PlacesView.Row::depth).containsExactly(0, 1, 2, 3, 4, 5, 6, 6, 6);
    }

    @Test
    void aChosenBodySaysWhatItGoesAroundAndHowFar() {
        catalog = new PlaceCatalog(
                List.of(), List.of(body("test:sun", null, null), body("test:rock", "test:sun", 150.0)), List.of());
        page().act("reload");
        PlacesScreen page = page();
        page.act("choose:test:rock");

        assertThat(details(page).facts())
                .anyMatch(fact -> fact.startsWith("Goes around: sun"))
                .anyMatch(fact -> fact.startsWith("Distance from it: 150 km"))
                .anyMatch(fact -> fact.equals("One round: unknown"));
        assertThat(status(page, "rock")).isEqualTo("Facts only");
    }

    @Test
    void aPlaceThatIsOffHasARowAndOnlyAnAdminReadsWhy() {
        catalog = new PlaceCatalog(
                List.of(space()),
                List.of(new PlaceCatalog.Problem("test.rock.json", "the world is taken", Optional.of("test:rock"))));
        page().act("reload");
        PlacesScreen page = page();
        page.act("choose:test:rock");

        assertThat(page.view().places()).extracting(PlacesView.Row::id).contains("test:rock");
        assertThat(status(page, "rock")).isEqualTo("Unavailable: the world is taken");
        assertThat(details(page).facts()).containsExactly("Unavailable: the world is taken");
        assertThat(button(page, "go").enabled()).isFalse();

        rights.remove(RELOAD);
        assertThat(status(page, "rock")).isEqualTo("Unavailable");
        assertThat(page.view().toString()).doesNotContain("the world is taken");
    }

    @Test
    void onlyAnAdminReadsWhyAWorldDidNotOpen() {
        rights.remove(RELOAD);
        opening = CompletableFuture.failedFuture(new IllegalStateException("there is no terrain file"));
        PlacesScreen page = page();
        page.act("choose:" + MOON);
        page.act("go");

        assertThat(status(page, "Moon")).isEqualTo("Unavailable");
        assertThat(page.view().note()).contains("Moon").doesNotContain("terrain file");
        assertThat(messenger.sent.toString()).doesNotContain("terrain file");
    }

    @Test
    void aPlaceThatGoesOffWhileThePageIsOpenCannotBeGoneToAndComesBack() {
        PlacesScreen page = page();
        page.view();
        PlaceCatalog whole = catalog;
        catalog = new PlaceCatalog(
                List.of(space()),
                List.of(new PlaceCatalog.Problem("moon.json", "gravity is wrong", Optional.of(MOON))));
        places("reload");

        page.act("go");
        seconds(1);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(page.view().note()).isEqualTo("Moon is unavailable: gravity is wrong");
        rights.remove(RELOAD);
        page.act("go");
        assertThat(page.view().note()).isEqualTo("moon is unavailable.");
        rights.add(RELOAD);
        assertThat(details(page).title()).isEqualTo("moon");
        assertThat(button(page, "go").enabled()).isFalse();

        catalog = whole;
        places("reload");
        assertThat(details(page).title()).isEqualTo("Moon");
        assertThat(button(page, "go").enabled()).isTrue();
    }

    @Test
    void anOldPageNeverSendsAPlayerToAnotherPlaceThanItShowed() {
        PlacesScreen page = page();
        page.view();
        catalog = new PlaceCatalog(List.of(space()), List.of());
        places("reload");

        page.act("go");
        seconds(1);

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(page.view().note()).isEqualTo("Moon is unavailable.");
    }

    private static SkyBody body(String id, String around, Double distance) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new SkyBody(
                id,
                id,
                unknown,
                unknown,
                Optional.ofNullable(around)
                        .map(parent -> new Orbit(
                                parent,
                                distance == null ? unknown : new Fact.Known<>(distance, "", Optional.empty(), true),
                                unknown,
                                unknown,
                                false)),
                Optional.empty());
    }

    private static final double AU = 149_597_870.7;

    /** On day 0 every planet stands in one line with the Sun, on the same side of it. */
    private void sky() {
        catalog = new PlaceCatalog(
                List.of(),
                List.of(
                        body("multiversaltale:sun", null, null),
                        planet("multiversaltale:earth", AU, 365.256),
                        body("multiversaltale:moon", "multiversaltale:earth", 384_400.0),
                        planet("test:inner", AU / 2, 130.0),
                        planet("test:mars", 2 * AU, 687.0),
                        body("test:lost", "multiversaltale:sun", AU)),
                List.of());
        skyClocks.main = SkyModel.time(0);
        page().act("reload");
    }

    private static SkyBody planet(String id, double distance, double period) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        Orbit orbit = new Orbit(
                "multiversaltale:sun",
                new Fact.Known<>(distance, "", Optional.empty(), true),
                new Fact.Known<>(period, "", Optional.empty(), true),
                unknown,
                false);
        return new SkyBody(id, id, unknown, unknown, Optional.of(orbit), Optional.empty());
    }

    private List<String> lines(String id) {
        PlacesScreen screen = page();
        screen.act("choose:" + id);
        return details(screen).facts().stream()
                .filter(fact -> fact.startsWith("Now:") || fact.startsWith("Seen"))
                .toList();
    }

    @Test
    void thePageSaysHowFarABodyIsAndWhetherItIsSeenByDay() {
        sky();

        assertThat(lines("multiversaltale:sun")).containsExactly("Now: 1 AU from here");
        assertThat(lines("multiversaltale:earth")).isEmpty();
        // Farther out than we are, so on the side away from the Sun; farther in, towards it.
        assertThat(lines("test:mars")).containsExactly("Now: 1 AU from here", "Seen by night");
        assertThat(lines("test:inner")).containsExactly("Now: 0.5 AU from here", "Seen by day");
        assertThat(lines("multiversaltale:moon")).containsExactly("Now: 384400 km from here", "Seen by night");
    }

    @Test
    void aPlanetWithoutAPeriodIsUnknown() {
        sky();

        assertThat(lines("test:lost")).containsExactly("Now: unknown");
    }

    /** In open space the block says where the player really is: by the Moon, about 27 km a block. */
    @Test
    void inOpenSpaceTheDistancesFollowThePlayerAndSayNothingOfDayOrNight() throws Exception {
        sky();
        catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new net.ofatech.multiversaltale.fakes.RecordingLog())
                .load();
        page().act("reload");
        areas.build(SkySettings.rules(settings));
        String space = catalog.places().stream()
                .filter(found -> found.id().equals("multiversaltale:open_space"))
                .findFirst()
                .orElseThrow()
                .worldName();

        ana.head = new Spot(space, 640, 0, 0);

        assertThat(lines("multiversaltale:moon")).containsExactly("Now: 17376.1 km from here");
        assertThat(lines("multiversaltale:earth")).containsExactly("Now: 401776.1 km from here");
    }

    /** The sheet's Moon would shade a spot under it from a sun overhead; the Sun in the sky model is level. */
    @Test
    void theDangersInOpenSpaceTakeTheSunFromThePosition() throws Exception {
        sky();
        Files.writeString(
                folder.resolve("open_space.json"), "{\"starlight\": {\"cold\": 100, \"heat\": 500, \"full\": 1000}}");
        catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new net.ofatech.multiversaltale.fakes.RecordingLog())
                .load();
        page().act("reload");
        areas.build(SkySettings.rules(settings));
        String space = catalog.places().stream()
                .filter(found -> found.id().equals("multiversaltale:open_space"))
                .findFirst()
                .orElseThrow()
                .worldName();
        net.ofatech.multiversaltale.fakes.FakeBody body =
                new net.ofatech.multiversaltale.fakes.FakeBody(new Spot(space, 0, -200, 0));
        body.inSun = true;

        assertThat(exposure.of(body).strength(Danger.HEAT)).isEqualTo(1);
    }

    @Test
    void thereAreNoSuchLinesWhileTheSkyIsHytales() {
        sky();
        settings.realism = Realism.OFF;

        assertThat(lines("multiversaltale:sun")).isEmpty();
    }

    @Test
    void reloadNamesTheSkyFilesThatAreNotRead() {
        skyFiles.problems = List.of(new PlaceCatalog.Problem("sky_events/a.json", "not readable"));

        assertThat(places("reload")).contains("sky_events/a.json: not readable");
    }

    @Test
    void onceTheServerHasStartedFilesWithoutAPlaceAreReported() {
        assertThat(allModsReported).isFalse();

        events.publish(new ServerStarted());

        assertThat(allModsReported).isTrue();
    }

    @BeforeEach
    void start() {
        RecordingLog log = new RecordingLog();
        stationStore = new JsonStationStore(folder, log);
        events = new DomainEventBus(log);
        FakeScheduler scheduler = new FakeScheduler();
        fakeScheduler = scheduler;
        Places places = Places.withoutOwners(new PlaceSource() {
            @Override
            public PlaceCatalog load() {
                return catalog;
            }

            @Override
            public PlaceCatalog load(List<String> fromMods, Set<String> off, boolean allModsStarted) {
                allModsReported |= allModsStarted;
                return catalog;
            }
        });
        placeRegistry = places;
        exposure = new PlaceExposure(places, SettledAir.of(places));
        Dangers registry = new Dangers(new RecordingLog());
        DangerModule dangers = new DangerModule(
                exposure,
                turns::add,
                registry,
                NoZones.make(),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        PlaceWorlds worlds = new PlaceWorlds(places, place -> opening, log, clock);
        DriftModule drifting = new DriftModule(
                places,
                everyTick -> tick = everyTick,
                new OpenBodies(places, worlds, (who, node) -> rights.contains(node)),
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        GiveUpModule givingUp = new GiveUpModule(
                turns::add,
                drifting,
                dangers,
                clock,
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        CallModule calls = new CallModule(
                turns::add,
                places,
                drifting,
                dangers,
                data,
                clock,
                openCalls -> {},
                new net.ofatech.multiversaltale.application.event.DomainEventBus(
                        new net.ofatech.multiversaltale.fakes.RecordingLog()));
        ReturnPoints returnPoints = new ReturnPoints(
                places, turns::add, world -> world.startsWith("test_land") || world.equals(QUIET_HOLLOW_WORLD));
        Hands hands = new Hands();
        areas = new SpaceAreas(
                places,
                new NoMovers(),
                new OneWorldLayouts(folder, new net.ofatech.multiversaltale.fakes.RecordingLog()),
                skyClocks,
                new net.ofatech.multiversaltale.fakes.RecordingLog());
        Travel travel = new Travel(
                places,
                areas,
                worlds,
                returnPoints,
                givingUp,
                hands,
                (who, node) -> rights.contains(node),
                new net.ofatech.multiversaltale.domain.ports.game.Bodies() {
                    @Override
                    public void everySecond(Consumer<LivingBody> turn) {
                        turns.add(turn);
                    }

                    @Override
                    public void onRevived(Consumer<PlayerId> listener) {
                        revivals.add(listener);
                    }
                },
                messenger,
                (who, key) -> ENGLISH.getOrDefault(key, key),
                clock,
                scheduler,
                log,
                events,
                events::publish,
                new GhostModule(null, null, null, null),
                null,
                new Arrivals(clock),
                null);
        this.travel = travel;
        Survivors survivors = new Survivors(turns::add, places, travel, data);
        SkyEntries skies = new SkyEntries(skyFiles, log, clock);
        stations = new Stations(
                stationStore,
                null,
                null,
                places,
                worlds,
                (who, node) -> rights.contains(node),
                log,
                events::publish,
                areas,
                new Rooms(places, new FakeClock(), Runnable::run));
        stations.use(player -> false, null, stationClaims);
        module = new PlacesModule(
                places,
                worlds,
                exposure,
                travel,
                returnPoints,
                givingUp,
                survivors,
                calls,
                drifting,
                skies,
                new SkyPanel(
                        skyRunner = new SkyRunner(
                                skies,
                                places,
                                name -> true,
                                skyClocks,
                                new FakeSkyWorlds("default"),
                                messenger,
                                (who, key) -> ENGLISH.getOrDefault(key, key),
                                (who, node) -> rights.contains(node),
                                events,
                                new net.ofatech.multiversaltale.fakes.FakeCrops()),
                        hands,
                        (who, key) -> ENGLISH.getOrDefault(key, key),
                        (who, node) -> rights.contains(node)),
                turns::add,
                hands,
                (who, node) -> rights.contains(node),
                (who, key) -> {
                    translated.add(key);
                    return pageLanguage.getOrDefault(key, key);
                },
                messenger,
                clock,
                (who, screen) -> opened.add(screen),
                zones,
                skyClocks,
                areas);
        module.stations(stations);
        command = new PlacesCommand(module);
        SpaceModule spaceModule = new SpaceModule(
                turns::add,
                drifting,
                dangers,
                registry,
                calls,
                (who, screen) -> {
                    spaceOpened.add(who);
                    spaceScreens.add(screen);
                },
                (who, key) -> ENGLISH.getOrDefault(key, key),
                module,
                givingUp,
                messenger,
                clock);
        layers = () -> new RealmModule(
                places,
                module,
                turns::add,
                hands,
                new FakeSkyWorlds("default"),
                (who, node) -> rights.contains(node),
                (who, key) -> ENGLISH.getOrDefault(key, key),
                messenger,
                events,
                events::publish,
                scheduler,
                views,
                portals,
                new GhostModule(null, null, null, places));
        realms = layers.get();
        realmCommand = new RealmCommand(realms, hands);
        spaceCommand = new SpaceCommand(
                givingUp, calls, module, (who, key) -> ENGLISH.getOrDefault(key, key), null, null, spaceModule);

        offered = new HashMap<>();
        offered.put(PlaceSettings.class, settings);
        offered.put(
                net.ofatech.multiversaltale.domain.ports.game.Claims.class,
                (net.ofatech.multiversaltale.domain.ports.game.Claims) (who, spot) -> mayUseHere);
        offered.put(
                net.ofatech.multiversaltale.domain.ports.place.SkyTables.class,
                new net.ofatech.multiversaltale.fakes.FakeSkyTables());
        offered.put(DangerRatings.class, (DangerRatings) (who, danger) -> ratings.getOrDefault(danger, Rating.NORMAL));
        offered.put(ReturnStore.class, new Store());
        offered.put(Combat.class, (Combat) who -> fighting);
        offered.put(Groups.class, (Groups) who -> group);
        if (radiationPace != null) {
            offered.put(RadiationPace.class, radiationPace);
        }
        offered.put(CallDisplay.class, new CallDisplay() {
            @Override
            public void received(PlayerId to, EmergencyCall call) {
                called.add(to);
            }

            @Override
            public void calledForYou(PlayerId caller) {}
        });
        // As in the runtime: what the platforms offer is there at start, not at setup.
        starting = new boolean[] {false};
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return Optional.ofNullable(starting[0] ? offered.get(capability) : null)
                        .map(capability::cast);
            }
        };
        context = new ModuleContext(capabilities, null, events, scheduler, log);
        this.skies = skies;
        offered.put(net.ofatech.multiversaltale.domain.ports.place.PlayerKeep.class, keep);
        offered.put(
                net.ofatech.multiversaltale.domain.ports.game.ActGuards.class,
                (net.ofatech.multiversaltale.domain.ports.game.ActGuards) (held, reason, wayOut) -> {
                    holds.put(wayOut + " " + reason, held);
                    return () -> holds.remove(wayOut + " " + reason);
                });
        offered.put(TeleportRequests.class, (TeleportRequests) rule -> {
            teleports.add(rule);
            return () -> teleports.remove(rule);
        });
        List.of(dangers, drifting, givingUp, calls, returnPoints, travel, survivors, module, realms, spaceModule)
                .forEach(each -> {
                    starting[0] = false;
                    each.setup(context);
                    starting[0] = true;
                    each.start(context);
                });
        seconds(1);
    }

    private static final String VEIL = "test:veil";
    private static final Spot ON_THE_MOON = new Spot("multiversaltale_moon", 0, 64, 0);

    /** A layer of the Moon, with ana standing there and realms open. */
    private final List<TeleportRequests.Rule> teleports = new java.util.ArrayList<>();

    /** What ControlCore asks when a request is accepted, and again before the move. */
    private boolean mayTeleport(FakeBody traveller, FakeBody other) {
        return teleports.stream()
                .allMatch(rule ->
                        rule.mayTravel(traveller.player(), other.player(), traveller.head.world(), other.head.world()));
    }

    private final Map<String, java.util.function.Predicate<PlayerId>> holds = new HashMap<>();
    private static final String HOLD = "realm multiversaltale.realm.watch_held";

    /** A veil that names these as its watchers and lets those inside see out. */
    private void veilWatchedBy(PlayerId... watchers) {
        catalog = new PlaceCatalog(
                List.of(moon(), space()),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of(new Realm(
                        VEIL,
                        "The Veil",
                        "multiversaltale:moon",
                        Map.of(Channel.SEEING, Crossing.OUT, Channel.CHAT, Crossing.BOTH),
                        true,
                        false,
                        false,
                        Set.of(watchers))));
        places("reload");
    }

    /** The friend in the veil, ana beside them in the normal layer and named by its sheet. */
    private void watchable() {
        ana.head = ON_THE_MOON;
        friend.head = ON_THE_MOON;
        veilWatchedBy(player);
        realms.enter(friend.player(), VEIL);
        seconds(1);
    }

    private boolean held() {
        return holds.get(HOLD).test(player);
    }

    /** Whether anything of watching still holds ana. */
    private boolean stillWatching() {
        return realms.watching(player).isPresent()
                || held()
                || views.hands.barred(player, ana.head.world())
                || views.hands.onlyWatches(player, ana.head.world());
    }

    @Test
    void onlyWhomTheSheetNamesAndAdminsWatch() {
        ana.head = ON_THE_MOON;
        veilWatchedBy(friend.player());
        assertThat(realms.askWatch(player, VEIL)).isEqualTo(Entered.CLOSED);
        assertThat(realm("watch " + VEIL)).isEqualTo(english("watch_closed"));

        rights.add(RealmModule.ADMIN);
        assertThat(realms.askWatch(player, VEIL)).isEqualTo(Entered.OK);

        realms.unwatch(player);
        rights.remove(RealmModule.ADMIN);
        veilWatchedBy(player);
        assertThat(realm("watch " + VEIL)).isEqualTo(english("watch_ok"));
        assertThat(messenger.textsTo(player)).contains(english("watch_started").replace("{realm}", "The Veil"));
    }

    @Test
    void watchingIsFromOutsideAndInItsWorld() {
        watchable();
        realms.enter(player, VEIL);
        assertThat(realms.askWatch(player, VEIL)).isEqualTo(Entered.INSIDE);
        realms.leave(player);

        ana.head = HOME;
        assertThat(realms.askWatch(player, VEIL)).isEqualTo(Entered.OTHER_WORLD);
        assertThat(realms.askWatch(player, "test:none")).isEqualTo(Entered.UNKNOWN);
    }

    @Test
    void aWatcherSeesInAndIsNeverSeenFromInside() {
        watchable();
        assertThat(see()).containsExactly(false, true);
        views.updated.clear();

        realms.askWatch(player, VEIL);

        assertThat(see()).containsExactly(true, false);
        assertThat(views.updated).containsExactly((PlayerId) null);
    }

    @Test
    void aWatcherIsSeenInTheNormalWorldAsBefore() {
        watchable();
        realms.leave(friend.player());

        realms.askWatch(player, VEIL);

        assertThat(see()).containsExactly(true, true);
    }

    @Test
    void nobodyReadsOrHearsAWatcherAndNobodyInsideHitsThem() {
        watchable();
        realms.askWatch(player, VEIL);
        String moon = ana.head.world();

        assertThat(read().get(1)).isFalse();
        assertThat(heard(Channel.VOICE).get(1)).isFalse();
        assertThat(views.sight.hears(Channel.CHAT, player, moon, player, moon)).isFalse();
        assertThat(views.sight.perceives(Channel.HITTING, friend.player(), moon, player, moon))
                .isFalse();

        realms.leave(friend.player());
        assertThat(read().get(1)).isFalse();
        assertThat(views.sight.perceives(Channel.HITTING, player, moon, friend.player(), moon))
                .isFalse();
    }

    @Test
    void aWatchersHandsAreHeldAndTheyAreToldWhyOnce() {
        watchable();
        assertThat(stillWatching()).isFalse();
        realms.askWatch(player, VEIL);

        assertThat(held()).isTrue();
        assertThat(views.hands.onlyWatches(player, ana.head.world())).isTrue();
        assertThat(reachesForABlock()).isFalse();
        assertThat(reachesForABlock()).isFalse();
        assertThat(messenger.textsTo(player))
                .filteredOn(english("watch_held")::equals)
                .hasSize(1);
    }

    @Test
    void theOnlyCommandOfAWatcherIsTheWayOut() {
        watchable();
        realms.askWatch(player, VEIL);

        assertThat(realm("enter " + VEIL)).isEqualTo(english("watching"));
        assertThat(realm("watch " + VEIL)).isEqualTo(english("watching"));
        assertThat(saved(player)).isEmpty();
        assertThat(realm("unwatch")).isEqualTo(english("unwatched"));
        assertThat(realm("unwatch")).isEqualTo(english("not_watching"));
        assertThat(stillWatching()).isFalse();

        realms.askWatch(player, VEIL);
        assertThat(realm("leave")).isEqualTo(english("unwatched"));
        assertThat(stillWatching()).isFalse();
    }

    @Test
    void aWatcherTravelsNowhere() {
        watchable();
        realms.askWatch(player, VEIL);

        assertThat(module.travelFor(player, SPACE).join()).isEqualTo(TripEnd.WATCHING);
        assertThat(mayTeleport(ana, friend)).isFalse();
        realms.leave(friend.player());
        assertThat(mayTeleport(ana, friend)).isFalse();
        assertThat(mayTeleport(friend, ana)).isFalse();

        realms.unwatch(player);
        assertThat(mayTeleport(ana, friend)).isTrue();
    }

    @Test
    void quittingEndsWatching() {
        watchable();
        realms.askWatch(player, VEIL);

        events.publish(new net.ofatech.multiversaltale.domain.event.PlayerLeft(new PlayerInfo(player, "Ana")));

        assertThat(stillWatching()).isFalse();
    }

    @Test
    void anotherWorldEndsWatching() {
        watchable();
        realms.askWatch(player, VEIL);
        ana.head = HOME;
        assertThat(views.hands.barred(player, HOME.world())).isFalse();
        assertThat(views.hands.onlyWatches(player, HOME.world())).isFalse();

        seconds(1);

        assertThat(stillWatching()).isFalse();
        assertThat(messenger.textsTo(player)).contains(english("unwatched"));
    }

    @Test
    void losingTheRightEndsWatching() {
        watchable();
        realms.askWatch(player, VEIL);
        seconds(2);
        assertThat(held()).isTrue();

        veilWatchedBy(friend.player());
        seconds(1);
        assertThat(stillWatching()).isFalse();

        rights.add(RealmModule.ADMIN);
        realms.askWatch(player, VEIL);
        rights.remove(RealmModule.ADMIN);
        seconds(1);
        assertThat(stillWatching()).isFalse();
    }

    @Test
    void aModsWatcherNeedsNoRight() {
        watchable();
        veilWatchedBy();

        assertThat(realms.watch(player, VEIL)).isEqualTo(Entered.OK);
        seconds(2);

        assertThat(realms.watching(player)).contains(VEIL);
    }

    @Test
    void aRealmThatIsGoneEndsWatching() {
        watchable();
        realms.askWatch(player, VEIL);
        catalog = new PlaceCatalog(List.of(moon(), space()), List.of());
        places("reload");

        seconds(1);

        assertThat(stillWatching()).isFalse();
    }

    @Test
    void aModThatPutsAWatcherInTheRealmEndsTheWatching() {
        watchable();
        realms.askWatch(player, VEIL);

        assertThat(realms.enter(player, VEIL)).isEqualTo(Entered.OK);

        assertThat(realms.watching(player)).isEmpty();
        assertThat(held()).isFalse();
    }

    @Test
    void stoppingTheModEndsWatching() {
        watchable();
        realms.askWatch(player, VEIL);

        realms.shutdown();

        assertThat(realms.watching(player)).isEmpty();
        assertThat(holds).doesNotContainKey(HOLD);
    }

    @Test
    void thePageOffersWatchingToThoseWhoMay() {
        watchable();
        PlacesScreen page = page();
        page.act("choose:" + VEIL);
        assertThat(button(page, "realm:watch").enabled()).isTrue();

        page.act("realm:watch");
        assertThat(realms.watching(player)).contains(VEIL);
        assertThat(page.view().buttons()).extracting(PlacesView.Button::action).doesNotContain("realm:enter");

        page.act("realm:unwatch");
        assertThat(stillWatching()).isFalse();

        veilWatchedBy();
        assertThat(page.view().buttons()).extracting(PlacesView.Button::action).doesNotContain("realm:watch");
    }

    private void veil(boolean playersMayEnter, boolean stayOnDeath) {
        catalog = new PlaceCatalog(
                List.of(moon(), space()),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of(new net.ofatech.multiversaltale.domain.model.place.Realm(
                        VEIL, "The Veil", "multiversaltale:moon", Map.of(), playersMayEnter, false, stayOnDeath)));
        places("reload");
        ana.head = ON_THE_MOON;
    }

    /** What a module started now reads from the save: a module keeps what it has read once. */
    private Optional<String> saved(PlayerId who) {
        RealmModule fresh = layers.get();
        fresh.start(context);
        return fresh.of(who);
    }

    private String realm(String action) {
        return realmCommand.execute(words(action)).value().text().orElse("");
    }

    private String english(String key) {
        return ENGLISH.get("multiversaltale.realm." + key);
    }

    @Test
    void aPlayerEntersOnlyWhereTheSheetAllowsAndAnAdminAlways() {
        veil(false, false);
        assertThat(realms.ask(player, VEIL)).isEqualTo(Entered.CLOSED);
        rights.add(RealmModule.ADMIN);
        assertThat(realms.ask(player, VEIL)).isEqualTo(Entered.OK);

        rights.clear();
        rights.add(RELOAD);
        realms.leave(player);
        veil(true, false);
        assertThat(realms.ask(player, VEIL)).isEqualTo(Entered.OK);
    }

    @Test
    void aModNeedsNoLeaveFromTheSheetAndWhoEntersIsToldOfWatchers() {
        veil(false, false);

        assertThat(realms.enter(player, VEIL)).isEqualTo(Entered.OK);

        assertThat(saved(player)).contains(VEIL);
        assertThat(messenger.textsTo(player)).containsExactly(english("entered").replace("{realm}", "The Veil"));
        assertThat(realms.enter(player, VEIL)).isEqualTo(Entered.ALREADY);
        assertThat(messenger.textsTo(player)).hasSize(1);
    }

    @Test
    void aRealmIsOnlyEnteredFromItsOwnWorld() {
        veil(true, false);
        assertThat(realms.enter(player, "test:none")).isEqualTo(Entered.UNKNOWN);
        ana.head = HOME;

        assertThat(realms.enter(player, VEIL)).isEqualTo(Entered.OTHER_WORLD);
    }

    @Test
    void anotherModCanRefuseTheEntering() {
        veil(true, false);
        events.subscribe(
                net.ofatech.multiversaltale.domain.event.RealmEntering.class,
                net.ofatech.multiversaltale.domain.event.RealmEntering::cancel);

        assertThat(realms.enter(player, VEIL)).isEqualTo(Entered.REFUSED);
        assertThat(saved(player)).isEmpty();
    }

    @Test
    void leavingIsAnnouncedOnce() {
        veil(true, false);
        List<Object> left = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.RealmLeft.class, left::add);
        realms.enter(player, VEIL);

        assertThat(realms.leave(player)).isTrue();
        assertThat(realms.leave(player)).isFalse();
        fakeScheduler.runAll();

        assertThat(left).containsExactly(new net.ofatech.multiversaltale.domain.event.RealmLeft(player, VEIL));
    }

    @Test
    void whoStaysInTheWorldStaysInTheRealm() {
        veil(true, false);
        realms.enter(player, VEIL);

        seconds(2);

        assertThat(saved(player)).contains(VEIL);
    }

    @Test
    void anotherWorldLeavesTheRealm() {
        veil(true, false);
        realms.enter(player, VEIL);
        ana.head = HOME;

        seconds(1);

        assertThat(saved(player)).isEmpty();
        assertThat(messenger.textsTo(player)).contains(english("left"));
    }

    @Test
    void aRealmThatIsGoneLetsItsPlayersOut() {
        veil(true, false);
        realms.enter(player, VEIL);
        catalog = new PlaceCatalog(List.of(moon(), space()), List.of());
        places("reload");

        seconds(1);

        assertThat(saved(player)).isEmpty();
    }

    @Test
    void deathLeavesTheRealmUnlessItsSheetSaysStay() {
        veil(true, true);
        realms.enter(player, VEIL);
        ana.dead = true;
        seconds(1);
        assertThat(saved(player)).contains(VEIL);

        veil(true, false);
        seconds(1);
        assertThat(saved(player)).isEmpty();
    }

    @Test
    void aRespawnLeavesTheRealmUnlessItsSheetSaysStay() {
        veil(true, true);
        realms.enter(player, VEIL);
        realms.revived(player);
        assertThat(saved(player)).contains(VEIL);

        veil(true, false);
        realms.revived(player);
        assertThat(saved(player)).isEmpty();
    }

    @Test
    void aRealmOfTheMainWorldIsEnteredThere() {
        veil(true, false);
        catalog = new PlaceCatalog(
                List.of(moon(), space()),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of(new net.ofatech.multiversaltale.domain.model.place.Realm(
                        VEIL,
                        "The Veil",
                        net.ofatech.multiversaltale.domain.model.sky.SkyEvent.MAIN_WORLD,
                        Map.of(),
                        true,
                        false,
                        false)));
        places("reload");
        ana.head = HOME;

        assertThat(realms.ask(player, VEIL)).isEqualTo(Entered.OK);
        seconds(1);
        assertThat(saved(player)).contains(VEIL);
    }

    /** What Hytale does with a block ana reaches for. */
    private boolean reachesForABlock() {
        if (!views.hands.barred(player, ana.head.world())) {
            return true;
        }
        views.hands.refused(player);
        return false;
    }

    @Test
    void someoneInARealmTouchesNoBlockOfTheWorldAndIsToldWhyOnce() {
        veil(true, false);
        assertThat(reachesForABlock()).isTrue();
        realms.enter(player, VEIL);

        assertThat(reachesForABlock()).isFalse();
        assertThat(reachesForABlock()).isFalse();

        assertThat(messenger.textsTo(player))
                .filteredOn(english("hands_off")::equals)
                .hasSize(1);
    }

    @Test
    void leavingAlwaysWorksAndTheNextRealmSaysWhyAgain() {
        veil(true, false);
        realms.enter(player, VEIL);
        reachesForABlock();

        realm("leave");
        assertThat(reachesForABlock()).isTrue();
        realms.enter(player, VEIL);
        reachesForABlock();

        assertThat(messenger.textsTo(player))
                .filteredOn(english("hands_off")::equals)
                .hasSize(2);
    }

    @Test
    void aRealmWhoseSheetAllowsBlocksLetsThemBeUsed() {
        veil(true, false);
        catalog = new PlaceCatalog(
                List.of(moon(), space()),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of(new net.ofatech.multiversaltale.domain.model.place.Realm(
                        VEIL, "The Veil", "multiversaltale:moon", Map.of(), true, true, false)));
        places("reload");
        realms.enter(player, VEIL);

        assertThat(reachesForABlock()).isTrue();
    }

    @Test
    void theRealmOfAnotherWorldHoldsNobodysHands() {
        veil(true, false);
        realms.enter(player, VEIL);
        ana.head = HOME;

        assertThat(reachesForABlock()).isTrue();
    }

    @Test
    void aTeleportRequestIsRefusedBetweenLayersAsTheyStandThen() {
        veil(true, false);
        friend.head = ON_THE_MOON;
        assertThat(mayTeleport(ana, friend)).isTrue();

        realms.enter(player, VEIL);
        assertThat(mayTeleport(ana, friend)).isFalse();
        assertThat(mayTeleport(friend, ana)).isFalse();

        realms.enter(friend.player(), VEIL);
        assertThat(mayTeleport(ana, friend)).isTrue();

        realm("leave");
        assertThat(mayTeleport(ana, friend)).isFalse();
    }

    @Test
    void theRealmOfAnotherWorldStopsNoTeleport() {
        veil(true, false);
        friend.head = HOME;
        realms.enter(player, VEIL);
        ana.head = HOME;

        assertThat(mayTeleport(ana, friend)).isTrue();
    }

    @Test
    void aStoppedModJudgesNoTeleport() {
        veil(true, false);
        int asked = teleports.size();
        realms.shutdown();

        assertThat(teleports).hasSize(asked - 1);
    }

    /** Whether ana sees the friend, then whether the friend sees ana. */
    private List<Boolean> see() {
        String anas = ana.head.world();
        String friends = friend.head.world();
        return List.of(
                views.sight.sees(player, anas, friend.player(), friends),
                views.sight.sees(friend.player(), friends, player, anas));
    }

    /** Ana in the realm, the friend beside her in the normal layer, both known for a turn. */
    private void apart() {
        veil(true, false);
        friend.head = ON_THE_MOON;
        realms.enter(player, VEIL);
        seconds(1);
    }

    @Test
    void someoneInARealmAndSomeoneOutsideDoNotSeeEachOther() {
        apart();

        assertThat(see()).containsExactly(false, false);
    }

    @Test
    void twoInTheSameRealmSeeEachOther() {
        apart();

        realms.enter(friend.player(), VEIL);

        assertThat(see()).containsExactly(true, true);
    }

    @Test
    void aRealmThatLetsSightInIsSeenIntoButNotOutOf() {
        veilLetting(Channel.SEEING, Crossing.IN);

        assertThat(see()).containsExactly(false, true);
    }

    @Test
    void whoJustChangedWorldIsSeenBeforeAnyTurnHasLetThemOut() {
        apart();

        ana.head = HOME;
        friend.head = HOME;

        assertThat(see()).containsExactly(true, true);
    }

    @Test
    void someoneInAnotherWorldIsNotSeparated() {
        apart();

        friend.head = HOME;

        assertThat(see()).containsExactly(true, true);
    }

    @Test
    void whoseRealmWasRemovedIsSeenBeforeAnyTurnHasLetThemOut() {
        apart();

        catalog = new PlaceCatalog(List.of(moon(), space()), List.of());
        places("reload");

        assertThat(see()).containsExactly(true, true);
    }

    @Test
    void whoeverIsNotKnownYetIsSeenAndSees() {
        apart();
        assertThat(views.sight.sees(player, null, friend.player(), "multiversaltale_moon"))
                .isTrue();
        assertThat(views.sight.sees(friend.player(), "multiversaltale_moon", player, null))
                .isTrue();

        // As at a join: nothing about them has been read yet.
        RealmModule fresh = layers.get();
        fresh.setup(context);
        fresh.start(context);

        assertThat(see()).containsExactly(true, true);
    }

    /** Whether ana reads the friend's message, then whether the friend reads ana's. */
    private List<Boolean> read() {
        return heard(Channel.CHAT);
    }

    private List<Boolean> heard(Channel channel) {
        String anas = ana.head.world();
        String friends = friend.head.world();
        return List.of(
                views.sight.hears(channel, player, anas, friend.player(), friends),
                views.sight.hears(channel, friend.player(), friends, player, anas));
    }

    private void veilLetting(Channel channel, Crossing crossing) {
        veil(true, false);
        catalog = new PlaceCatalog(
                List.of(moon(), space()),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of(new Realm(
                        VEIL, "The Veil", "multiversaltale:moon", Map.of(channel, crossing), true, false, false)));
        places("reload");
        friend.head = ON_THE_MOON;
        realms.enter(player, VEIL);
        seconds(1);
    }

    @Test
    void chatStaysInItsLayer() {
        apart();

        assertThat(read()).containsExactly(false, false);
    }

    @Test
    void aRealmThatLetsChatInIsReadFromOutsideAndReadsNothingOfIt() {
        veilLetting(Channel.CHAT, Crossing.IN);

        assertThat(read()).containsExactly(false, true);
        assertThat(see()).containsExactly(false, false);
    }

    @Test
    void voiceFollowsItsOwnRule() {
        veilLetting(Channel.VOICE, Crossing.OUT);

        assertThat(heard(Channel.VOICE)).containsExactly(true, false);
        assertThat(read()).containsExactly(false, false);
    }

    @Test
    void onlyTheOneTheRuleLetsCanHitAcrossLayers() {
        veilLetting(Channel.HITTING, Crossing.IN);
        String anas = ana.head.world();
        String friends = friend.head.world();

        boolean anaHits = views.sight.perceives(Channel.HITTING, player, anas, friend.player(), friends);
        boolean friendHits = views.sight.perceives(Channel.HITTING, friend.player(), friends, player, anas);

        assertThat(List.of(anaHits, friendHits)).containsExactly(false, true);
    }

    @Test
    void whoLeavesIsSeenAgainAtOnce() {
        apart();
        views.updated.clear();

        realms.leave(player);

        assertThat(see()).containsExactly(true, true);
        assertThat(views.updated).containsExactly((PlayerId) null);
    }

    @Test
    void enteringAndTheTurnBringThePlayerListsUpToDate() {
        veil(true, false);
        views.updated.clear();

        realms.enter(player, VEIL);
        assertThat(views.updated).containsExactly((PlayerId) null);

        views.updated.clear();
        seconds(1);
        assertThat(views.updated).containsExactly(player, friend.player());
    }

    @Test
    void stoppingTheModLetsEveryoneSeeEveryoneAtOnce() {
        apart();

        realms.shutdown();

        assertThat(see()).containsExactly(true, true);
        assertThat(views.together).isTrue();
    }

    @Test
    void stoppingTheModPutsThoseHereBackInTheNormalWorld() {
        veil(true, false);
        realms.enter(player, VEIL);

        realms.shutdown();

        assertThat(keep.kept.values()).allMatch(Map::isEmpty);
    }

    @Test
    void whoLeftTheServerBeforeTheStopIsStillInTheRealm() {
        veil(true, false);
        realms.enter(player, VEIL);

        events.publish(new net.ofatech.multiversaltale.domain.event.PlayerLeft(new PlayerInfo(player, "Ana")));
        realms.shutdown();

        assertThat(saved(player)).contains(VEIL);
    }

    @Test
    void theCommandEntersAndLeavesAndNamesTheRealmsHere() {
        veil(true, false);

        assertThat(realm("")).contains(VEIL);
        assertThat(realm("enter " + VEIL)).isEqualTo(english("ok"));
        assertThat(realm("leave")).isEqualTo(english("back"));
        assertThat(realm("leave")).isEqualTo(english("none"));
        assertThat(realm("enter")).contains("/realm enter");
    }

    @Test
    void thePageListsTheRealmUnderItsWorldAndItsButtonEntersAndLeaves() {
        veil(true, false);
        PlacesScreen page = page();
        assertThat(page.view().places())
                .extracting(PlacesView.Row::label)
                .containsExactly("Moon", "The Veil", "Open Space");

        page.act("choose:" + VEIL);
        page.act("realm:enter");
        assertThat(saved(player)).contains(VEIL);
        assertThat(status(page, "The Veil")).isEqualTo(ENGLISH.get("multiversaltale.places.here"));

        page.act("realm:leave");
        assertThat(saved(player)).isEmpty();
    }

    @Test
    void thePageListsOwnLandAsARealmAndReloadRemovesIt() {
        Map<String, String> sheets = new HashMap<>();
        sheets.put("group.json", """
                {"id":"test:group","name":"group","place":false}
                """);
        sheets.put("land.json", """
                {"id":"test:land","name":"land","in":"test:group","realm":{"playersMayEnter":true},
                 "world":{"terrain":"Land","weather":"Land_Sky"},
                 "gravity":{"value":2,"unit":"m/s2","rule":"a game rule"}}
                """);
        sheets.put("layer.json", """
                {"id":"test:layer","name":"layer","in":"test:land","place":false,"realm":{}}
                """);
        PlaceFiles source = new PlaceFiles(sheets, folder, new RecordingLog());
        catalog = source.load();
        PlacesScreen page = page();
        page.act("reload");

        assertThat(page.view().places())
                .extracting(row -> row.depth() + " " + row.id())
                .containsExactly("0 test:group", "1 test:land", "2 test:layer");
        page.act("choose:test:land");
        assertThat(details(page).facts())
                .contains("A realm with its own world.")
                .anyMatch(fact -> fact.contains("2 m/s2"));
        for (String language : Lang.LANGUAGES) {
            assertThat(Lang.read(language).get("multiversaltale.realm.own_land"))
                    .as(language)
                    .isNotBlank();
        }
        assertThat(page.view().buttons())
                .extracting(PlacesView.Button::action)
                .contains("go", "realm:enter")
                .doesNotContain("realm:leave", "realm:watch");
        places("go test:land");
        assertThat(ana.head.world()).isEqualTo("test_land");

        sheets.remove("land.json");
        catalog = source.load();
        page = page();
        page.act("reload");
        assertThat(page.view().places()).extracting(PlacesView.Row::id).containsExactly("test:group");
        assertThat(places("go test:land")).isEqualTo(ENGLISH.get("multiversaltale.travel.unknown_place"));
        seconds(1);
        assertThat(ana.head).isEqualTo(HOME);
    }

    private void ownLand(boolean open) {
        catalog = new PlaceFiles(
                        Map.of("land.json", """
                                {"id":"test:land","name":"land","realm":{"playersMayEnter":%s},
                                 "world":{"terrain":"Land","weather":"Land_Sky"},
                                 "pressure":{"value":0,"unit":"Pa","rule":"a game rule"}}
                                """.formatted(open), "land2.json", """
                                {"id":"test:land2","name":"land2","realm":{"playersMayEnter":true},
                                 "world":{"terrain":"Land","weather":"Land_Sky"}}
                                """), folder, new RecordingLog())
                .load();
        page().act("reload");
    }

    @Test
    void ownLandCommandUsesSheetRightsButPlacesGoStillNeedsTravel() {
        ownLand(false);
        rights.remove(TRAVEL);
        assertThat(realm("")).endsWith("test:land2");
        assertThat(realm("enter test:land")).isEqualTo(english("closed"));
        rights.add(RealmModule.ADMIN);
        assertThat(places("go test:land")).isEqualTo(ENGLISH.get("multiversaltale.travel.not_allowed"));
        realm("enter test:land");
        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(realm("enter test:land")).contains(ENGLISH.get("multiversaltale.travel.already_there"));
        assertThat(realm("watch test:land")).contains("own world");
    }

    @Test
    void ownLandPageAsksAboutDangerAndLeavesImmediatelyEvenInCombat() {
        ownLand(true);
        rights.remove(TRAVEL);
        settings.speed(Danger.PRESSURE, 1);
        PlacesScreen screen = page();
        screen.act("choose:test:land");
        screen.act("realm:enter");
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(screen.view().note()).contains("pressure");
        clock.now = clock.now.plusSeconds(2);
        screen.act("realm:enter");
        assertThat(ana.head.world()).isEqualTo("test_land");
        fighting = true;
        assertThat(button(screen, "realm:leave").enabled()).isTrue();
        screen.act("realm:leave");
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aPortalRefusesAnUnknownRealm() {
        landWithRealm("{\"playersMayEnter\": true, \"portal\": true}");
        assertThat(module.enterRealmPortal(player, "mymod:nope", Optional.empty()))
                .isCompletedWithValue(TripEnd.UNKNOWN_PLACE);
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.portal.unknown"));
    }

    @Test
    void aPortalRefusesAnEmptyId() {
        landWithRealm("{\"playersMayEnter\": true, \"portal\": true}");
        assertThat(module.enterRealmPortal(player, "", Optional.empty())).isCompletedWithValue(TripEnd.UNKNOWN_PLACE);
    }

    @Test
    void aPortalRefusesAHiddenLayer() {
        veil(false, false);
        assertThat(module.enterRealmPortal(player, VEIL, Optional.empty())).isCompletedWithValue(TripEnd.UNKNOWN_PLACE);
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.portal.unknown"));
    }

    @Test
    void aPortalRefusesAnOrdinaryPlace() {
        catalog = new PlaceCatalog(List.of(moon(), space()), List.of());
        page().act("reload");
        assertThat(module.enterRealmPortal(player, SPACE, Optional.empty())).isCompletedWithValue(TripEnd.NOT_ALLOWED);
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.portal.not_own_land"));
    }

    @Test
    void aPortalRefusesWhenTheSheetHasNoPortal() {
        landWithRealm("{\"playersMayEnter\": true}");
        assertThat(module.enterRealmPortal(player, "test:land", Optional.empty()))
                .isCompletedWithValue(TripEnd.NOT_ALLOWED);
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.portal.no_portal"));
    }

    @Test
    void aPortalRefusesWhenPortalIsFalse() {
        landWithRealm("{\"playersMayEnter\": true, \"portal\": false}");
        assertThat(module.enterRealmPortal(player, "test:land", Optional.empty()))
                .isCompletedWithValue(TripEnd.NOT_ALLOWED);
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.portal.no_portal"));
    }

    @Test
    void aPortalLetsAnOwnLandRealmThroughWithoutPermission() {
        rights.remove(TRAVEL);
        landWithRealm("{\"playersMayEnter\": false, \"portal\": true}");
        assertThat(module.enterRealmPortal(player, "test:land", Optional.empty()))
                .isCompletedWithValue(TripEnd.ARRIVED);
        fakeScheduler.runAll();
        assertThat(ana.head.world()).isEqualTo("test_land");
    }

    @Test
    void aPortalAsksAboutDangersFirstAndMovesOnTheSecondUse() {
        rights.remove(TRAVEL);
        landWithRealm("{\"playersMayEnter\": false, \"portal\": true}");
        settings.speed(Danger.PRESSURE, 1);
        assertThat(module.enterRealmPortal(player, "test:land", Optional.empty()))
                .isCompletedWithValue(TripEnd.ASKED);
        assertThat(ana.head.world()).isEqualTo("default");
        assertThat(messenger.textsTo(player))
                .anyMatch(text -> text.contains("no pressure") && text.contains("step away and come back"));
        // Step away and wait: the block question is answered, so the block takes the player.
        clock.now = clock.now.plusSeconds(2);
        ana.head = new Spot("default", 10, 64, 2);
        assertThat(module.enterRealmPortal(player, "test:land", Optional.empty()))
                .isCompletedWithValue(TripEnd.ARRIVED);
        fakeScheduler.runAll();
        assertThat(ana.head.world()).isEqualTo("test_land");
    }

    @Test
    void aPortalRefusedInAnotherPlayersClaim() {
        rights.remove(TRAVEL);
        landWithRealm("{\"playersMayEnter\": false, \"portal\": true}");
        mayUseHere = false;
        ana.head = new Spot("default", 0, 64, 0);
        assertThat(module.enterRealmPortal(player, "test:land", Optional.of(ana.head)))
                .isCompletedWithValue(TripEnd.NOT_ALLOWED);
        assertThat(ana.head.world()).isEqualTo("default");
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.portal.claimed"));
    }

    @Test
    void aPortalAllowedInUnclaimedLand() {
        rights.remove(TRAVEL);
        landWithRealm("{\"playersMayEnter\": false, \"portal\": true}");
        mayUseHere = true;
        assertThat(module.enterRealmPortal(player, "test:land", Optional.empty()))
                .isCompletedWithValue(TripEnd.ARRIVED);
        fakeScheduler.runAll();
        assertThat(ana.head.world()).isEqualTo("test_land");
    }

    @Test
    void aPortalTellsTheSameRefusalOnlyOnce() {
        landWithRealm("{\"playersMayEnter\": true}");
        module.enterRealmPortal(player, "test:land", Optional.empty());
        module.enterRealmPortal(player, "test:land", Optional.empty());
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.portal.no_portal"));
    }

    @Test
    void aLeaveBlockOutsideARegionSaysSo() {
        assertThat(module.leaveRealmBlock(player, Optional.empty())).isCompletedWithValue(TripEnd.LEFT);
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.realm.none"));
    }

    @Test
    void aLeaveBlockRefusedInAnotherPlayersClaim() {
        landWithRealm("{\"playersMayEnter\": true, \"portal\": true}");
        ana.head = new Spot("test_land", 0, 100, 0);
        mayUseHere = false;
        assertThat(module.leaveRealmBlock(player, Optional.of(ana.head))).isCompletedWithValue(TripEnd.NOT_ALLOWED);
        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(messenger.textsTo(player)).contains(ENGLISH.get("multiversaltale.portal.claimed"));
    }

    @Test
    void realmLeaveCommandStillWorksInsideAClaim() {
        landWithRealm("{\"playersMayEnter\": true, \"portal\": true}");
        ana.head = new Spot("test_land", 0, 100, 0);
        mayUseHere = false;
        realm("leave");
        fakeScheduler.runAll();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aLeaveBlockTakesThePlayerHomeByTheSamePathAsRealmLeave() {
        landWithRealm("{\"playersMayEnter\": true, \"portal\": true}");
        ana.head = new Spot("test_land", 0, 100, 0);
        assertThat(module.leaveRealmBlock(player, Optional.empty())).isCompletedWithValue(TripEnd.ARRIVED);
        fakeScheduler.runAll();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aPlayerArrivingByPortalIsNotBouncedStraightBack() {
        landWithRealm("{\"playersMayEnter\": true, \"portal\": true}");
        assertThat(module.enterRealmPortal(player, "test:land", Optional.empty()))
                .isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head.world()).isEqualTo("test_land");
        // The arrival pause (5 s) refuses an immediate second trip instead of bouncing the player.
        assertThat(module.enterRealmPortal(player, "test:land2", Optional.empty()))
                .isCompletedWithValue(TripEnd.TOO_SOON);
        assertThat(ana.head.world()).isEqualTo("test_land");
    }

    @Test
    void aLeaveBlockBesideTheArrivalDoesNotSendThePlayerStraightBack() {
        landWithRealm("{\"playersMayEnter\": true, \"portal\": true}");
        module.enterRealmPortal(player, "test:land", Optional.empty()).join();

        assertThat(module.leaveRealmBlock(player, Optional.empty())).isCompletedWithValue(TripEnd.TOO_SOON);
        assertThat(ana.head.world()).isEqualTo("test_land");
    }

    private void landWithRealm(String realm) {
        catalog = new PlaceFiles(
                        Map.of("land.json", """
                                        {"id":"test:land","name":"land","realm":%s,
                                         "world":{"terrain":"Land","weather":"Land_Sky"},
                                         "pressure":{"value":0,"unit":"Pa","rule":"a game rule"}}
                                        """.formatted(realm), "land2.json", """
                                        {"id":"test:land2","name":"land2","realm":{"playersMayEnter": true, "portal": true},
                                         "world":{"terrain":"Land","weather":"Land_Sky"},
                                         "pressure":{"value":0,"unit":"Pa","rule":"a game rule"}}
                                        """), folder, new RecordingLog())
                .load();
        page().act("reload");
    }

    @Test
    void ownLandApiKeepsFirstPointAndNotifiesOnceForEachWorldLeft() {
        ownLand(false);
        rights.clear();
        var api = new RealmsApiService(realms);
        List<String> left = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.RealmLeft.class, event -> left.add(event.realm()));
        assertThat(api.enter(player, "test:land")).isEqualTo(Entered.OK);
        assertThat(api.of(player)).contains("test:land");
        clock.now = clock.now.plusSeconds(6);
        assertThat(api.enter(player, "test:land2")).isEqualTo(Entered.OK);
        assertThat(points.get(player)).isEqualTo(HOME);
        assertThat(api.leave(player)).isTrue();
        fakeScheduler.runAll();
        assertThat(left).containsExactly("test:land", "test:land2");
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void placesGoAlsoAsksRealmEnteringAndHonorsItsCancellation() {
        ownLand(true);
        List<String> asked = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.RealmEntering.class, event -> {
            asked.add(event.realm());
            event.cancel();
        });
        places("go test:land");
        assertThat(asked).containsExactly("test:land");
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void ownLandDeathWithNoPointReturnsToMainAndDoesNotRepeat() {
        ownLand(true);
        ana.head = new Spot("test_land2", 0, 100, 0);
        seconds(1);
        revivals.forEach(revived -> revived.accept(player));
        seconds(1);
        assertThat(ana.head).isEqualTo(HOME);
        ana.head = new Spot("test_land2", 0, 100, 0);
        seconds(12);
        assertThat(ana.head.world()).isEqualTo("test_land2");
    }

    @Test
    void onlyOnePendingEntryIsAskedAndLogoutDiscardsIt() {
        ownLand(true);
        var api = new RealmsApiService(realms);
        List<String> asked = new ArrayList<>();
        events.subscribe(
                net.ofatech.multiversaltale.domain.event.RealmEntering.class, event -> asked.add(event.realm()));
        opening = new CompletableFuture<>();
        assertThat(api.enter(player, "test:land")).isEqualTo(Entered.OK);
        assertThat(api.enter(player, "test:land")).isEqualTo(Entered.REFUSED);
        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
        opening.complete(null);
        assertThat(asked).containsExactly("test:land");
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void stoppingTheModDiscardsAnOpeningTrip() {
        ownLand(true);
        opening = new CompletableFuture<>();
        assertThat(new RealmsApiService(realms).enter(player, "test:land")).isEqualTo(Entered.OK);
        travel.shutdown();
        opening.complete(null);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void quietHollowIsOffByDefaultAndNotListedOrEnterable() {
        withQuietHollow();
        assertThat(placeRegistry.all().stream().map(PlaceSheet::id)).doesNotContain(QUIET_HOLLOW);
        assertThat(placeRegistry.get(QUIET_HOLLOW)).isEmpty();
        assertThat(placeRegistry.in(QUIET_HOLLOW_WORLD)).isEmpty();
        ana.head = HOME;
        realm("enter " + QUIET_HOLLOW);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void anAddonCannotStealTheExampleRealmId() {
        // ids starting with ours are refused, whoever registers them.
        Places other = Places.withoutOwners(new PlaceSource() {
            private final PlaceCatalog empty = new PlaceCatalog(List.of(), List.of());

            @Override
            public PlaceCatalog load() {
                return empty;
            }

            @Override
            public PlaceCatalog load(List<String> fromMods, Set<String> off, boolean allModsStarted) {
                return empty;
            }

            @Override
            public String idOf(String sheet) {
                return com.google.gson.JsonParser.parseString(sheet)
                        .getAsJsonObject()
                        .get("id")
                        .getAsString();
            }
        });
        assertThatThrownBy(() -> other.register(
                        "othermod",
                        0,
                        "{\"id\":\"" + QUIET_HOLLOW
                                + "\",\"name\":\"x\",\"world\":{\"terrain\":\"t\",\"weather\":\"w\"}}"))
                .isInstanceOf(IllegalArgumentException.class)
                .message()
                .contains("ours");
    }

    @Test
    void exampleRealmTurnedOnFromTheSettingChangeNotificationCanBeEnteredAndLeft() {
        withQuietHollow();
        assertThat(placeRegistry.all().stream().map(PlaceSheet::id)).doesNotContain(QUIET_HOLLOW);
        // The setting is turned on through its change notification, exactly as ControlCore delivers it.
        settings.exampleRealm = true;
        settings.exampleRealm(true);
        assertThat(placeRegistry.all().stream().map(PlaceSheet::id)).contains(QUIET_HOLLOW);
        assertThat(placeRegistry.get(QUIET_HOLLOW)).isPresent();
        assertThat(placeRegistry.in(QUIET_HOLLOW_WORLD)).isPresent();
        realm("enter " + QUIET_HOLLOW);
        assertThat(ana.head.world()).isEqualTo(QUIET_HOLLOW_WORLD);
        realm("leave");
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void exampleRealmTurnedOffWhileInsideSendsThePlayerHome() {
        withQuietHollow();
        settings.exampleRealm = true;
        settings.exampleRealm(true);
        realm("enter " + QUIET_HOLLOW);
        assertThat(ana.head.world()).isEqualTo(QUIET_HOLLOW_WORLD);
        assertThat(points.get(player)).isEqualTo(HOME);
        // Turn the setting off through its change listener; the removed-sheet rule sends the player home.
        settings.exampleRealm = false;
        settings.exampleRealm(false);
        assertThat(placeRegistry.in(QUIET_HOLLOW_WORLD)).isEmpty();
        turns.forEach(turn -> turn.accept(ana));
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void exampleRealmTurnedOffWhileOfflineKeepsTheWayHome() {
        withQuietHollow();
        settings.exampleRealm = true;
        settings.exampleRealm(true);
        realm("enter " + QUIET_HOLLOW);
        assertThat(ana.head.world()).isEqualTo(QUIET_HOLLOW_WORLD);
        assertThat(points.get(player)).isEqualTo(HOME);
        // Leave the server while inside, then turn the setting off: the realm is gone but the way home is kept.
        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
        offline = true;
        settings.exampleRealm = false;
        settings.exampleRealm(false);
        assertThat(placeRegistry.in(QUIET_HOLLOW_WORLD)).isEmpty();
        assertThat(points.get(player)).isEqualTo(HOME);
        // Back on the server, still in the realm's world.
        offline = false;
        turns.forEach(turn -> turn.accept(ana));
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void exampleRealmAppliesAtStartWithoutANotification() {
        withQuietHollow();
        settings.exampleRealm = true;
        // Re-applying the setting at start (as ControlCore does from a saved file) lists the realm at once,
        // without waiting for a change notification.
        module.start(context);
        assertThat(placeRegistry.all().stream().map(PlaceSheet::id)).contains(QUIET_HOLLOW);
        assertThat(placeRegistry.get(QUIET_HOLLOW)).isPresent();
    }

    @Test
    void exampleRealmThroughTheRealSettingIsOffFirstAndOn() {
        withQuietHollow();
        // Off first: the real setting is off by default, so the realm is not listed.
        RealPlaceSettings off = new RealPlaceSettings();
        offered.put(PlaceSettings.class, off.settings);
        module.start(context);
        assertThat(placeRegistry.in(QUIET_HOLLOW_WORLD)).isEmpty();
        assertThat(placeRegistry.get(QUIET_HOLLOW)).isEmpty();

        // On: a fresh setting saved on, read at the same start, lists and reveals the realm.
        RealPlaceSettings on = new RealPlaceSettings();
        on.stored.put("multiversaltale:example-realm", true);
        offered.put(PlaceSettings.class, on.settings);
        module.start(context);
        assertThat(placeRegistry.in(QUIET_HOLLOW_WORLD)).isPresent();
        assertThat(placeRegistry.get(QUIET_HOLLOW)).isPresent();
    }

    @Test
    void theOtherUniverseIsOffByDefaultAndListsNothing() {
        withQuietHollow();

        assertThat(placeRegistry.get(OTHER_MARS)).isEmpty();
        assertThat(placeRegistry.bodies()).noneMatch(body -> body.id().startsWith("multiversaltale:other_"));
        assertThat(page().view().places()).noneMatch(row -> row.id().startsWith("multiversaltale:other_"));
        places("go other_mars");
        seconds(1);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void onlyAnAdminSeesAndReachesTheOtherUniverse() {
        withQuietHollow();
        settings.otherUniverses(true);
        rights.remove(RELOAD);

        assertThat(page().view().places()).noneMatch(row -> row.id().startsWith("multiversaltale:other_"));
        places("go other_mars");
        seconds(1);
        assertThat(ana.head).isEqualTo(HOME);

        rights.add(RELOAD);
        assertThat(page().view().places())
                .extracting(PlacesView.Row::id)
                .containsSubsequence("multiversaltale:other_universe", OTHER_MARS);
        assertThat(placeRegistry.get(OTHER_MARS).orElseThrow().fixedSky())
                .contains(net.ofatech.multiversaltale.domain.model.place.FixedSky.NIGHT);
    }

    @Test
    void turningTheOtherUniverseOffKeepsTheWayBack() {
        withQuietHollow();
        settings.otherUniverses(true);
        places("go other_mars");
        seconds(1);
        assertThat(ana.head.world()).isEqualTo(OTHER_MARS_WORLD);

        settings.otherUniverses(false);
        clock.now = clock.now.plusSeconds(60);
        places("back");
        seconds(1);

        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void anAddonFindsTheCounterpartOnlyWhileTheServerShowsIt() {
        withQuietHollow();
        PlaceService api = new PlaceService(placeRegistry, null, null, null, null);

        assertThat(api.counterpart(MARS, OTHER_UNIVERSE)).isEmpty();
        assertThat(api.universeOf(OTHER_MARS)).isEmpty();
        assertThat(api.sourceOf(OTHER_MARS)).isEmpty();

        settings.otherUniverses(true);
        assertThat(api.counterpart(MARS, OTHER_UNIVERSE)).contains(OTHER_MARS);
        assertThat(api.counterpart(MARS, "test:none")).isEmpty();
        assertThat(api.counterpart(OTHER_MARS, OTHER_UNIVERSE)).isEmpty();
        assertThat(api.universeOf(OTHER_MARS)).contains(OTHER_UNIVERSE);
        assertThat(api.universeOf(MARS)).isEmpty();
        assertThat(api.sourceOf(OTHER_MARS)).contains(MARS);
        assertThat(api.sourceOf(MARS)).isEmpty();
    }

    @Test
    void anAddonsTripToACounterpartPassesTheSameChecks() {
        withQuietHollow();
        assertThat(module.travelFor(player, OTHER_MARS).join()).isEqualTo(TripEnd.UNKNOWN_PLACE);

        settings.otherUniverses(true);
        rights.remove(RELOAD);
        assertThat(module.travelFor(player, OTHER_MARS).join()).isEqualTo(TripEnd.NOT_ALLOWED);
        assertThat(ana.head).isEqualTo(HOME);

        rights.add(RELOAD);
        var trip = module.travelFor(player, OTHER_MARS);
        seconds(1);
        assertThat(trip).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head.world()).isEqualTo(OTHER_MARS_WORLD);
    }

    private void withQuietHollow() {
        catalog = new PlaceFiles(PlaceFiles.shipped(), folder, new RecordingLog()).load();
        page().act("reload");
    }

    @Test
    void reloadingAClosedSheetStopsAnOpeningCommandTrip() {
        ownLand(true);
        opening = new CompletableFuture<>();
        realm("enter test:land");
        ownLand(false);
        opening.complete(null);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void removingTheDestinationStopsAnOpeningApiTrip() {
        ownLand(true);
        opening = new CompletableFuture<>();
        assertThat(new RealmsApiService(realms).enter(player, "test:land")).isEqualTo(Entered.OK);
        catalog = new PlaceCatalog(List.of(), List.of());
        page().act("reload");
        opening.complete(null);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void dyingWhileTheDestinationOpensDoesNotTravelAfterRespawn() {
        ownLand(true);
        opening = new CompletableFuture<>();
        realm("enter test:land");
        revivals.forEach(revived -> revived.accept(player));
        opening.complete(null);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void ownLandApiRefusesUnknownAndOffline() {
        ownLand(true);
        var api = new RealmsApiService(realms);
        assertThat(api.enter(player, "test:absent")).isEqualTo(Entered.UNKNOWN);
        offline = true;
        assertThat(api.enter(player, "test:land")).isEqualTo(Entered.NOT_ONLINE);
        assertThat(api.of(player)).isEmpty();
    }

    @Test
    void ownLandLeaveFallsBackToMainWhenTheReturnWorldIsGone() {
        ownLand(true);
        ana.head = new Spot("vanished", 3, 100, 4);
        realm("enter test:land");
        assertThat(points.get(player)).isEqualTo(new Spot("vanished", 3, 100, 4));
        returnWorldGone = true;
        realm("leave");
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void joinAfterLogoutAndStopKeepsOwnLandAndItsReturnPoint() {
        ownLand(true);
        realm("enter test:land");
        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
        travel.shutdown();
        realms.shutdown();
        assertThat(placement.instead(player, "test_land").join()).isEmpty();
        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(points.get(player)).isEqualTo(HOME);
    }

    @Test
    void leavingByPlacesBackAndExternalTeleportPublishesOneRealmLeftEach() {
        ownLand(true);
        List<String> left = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.RealmLeft.class, event -> left.add(event.realm()));
        places("go test:land");
        clock.now = clock.now.plusSeconds(6);
        places("back");
        assertThat(ana.head).isEqualTo(HOME);
        clock.now = clock.now.plusSeconds(6);
        realm("enter test:land2");
        ana.head = HOME;
        events.publish(new net.ofatech.multiversaltale.domain.event.PlayerJoined(new PlayerInfo(player, "Ana")));
        fakeScheduler.runAll();
        assertThat(left).containsExactly("test:land", "test:land2");
    }

    @Test
    void leaveCancelsAnOpeningTripFromOneOwnLandRealmToAnother() {
        ownLand(true);
        realm("enter test:land");
        clock.now = clock.now.plusSeconds(6);
        opening = new CompletableFuture<>();
        realm("enter test:land2");
        assertThat(ana.head.world()).isEqualTo("test_land");
        realm("leave");
        assertThat(ana.head).isEqualTo(HOME);
        opening.complete(null);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aFailedTripFromALayerLeavesTheLayerAndReturnPointAlone() {
        ownLand(true);
        ownLandWithLayer();
        assertThat(realms.enter(player, VEIL)).isEqualTo(Entered.OK);
        Spot old = new Spot("prior", 2, 70, 4);
        points.put(player, old);
        moveFails = true;
        assertThat(new RealmsApiService(realms).enter(player, "test:land")).isEqualTo(Entered.REFUSED);
        assertThat(realms.of(player)).contains(VEIL);
        assertThat(points.get(player)).isEqualTo(old);
    }

    @Test
    void leavingALayerForOwnLandDoesNotRestoreItOnReturn() {
        ownLand(true);
        ownLandWithLayer();
        List<String> left = new ArrayList<>();
        events.subscribe(net.ofatech.multiversaltale.domain.event.RealmLeft.class, event -> left.add(event.realm()));
        assertThat(realms.enter(player, VEIL)).isEqualTo(Entered.OK);
        realm("enter test:land");
        assertThat(realms.of(player)).contains("test:land");
        realm("leave");
        fakeScheduler.runAll();
        assertThat(left).containsExactly(VEIL, "test:land");
        assertThat(realms.of(player)).isEmpty();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aWatcherCannotEnterOwnLandThroughCommandOrApi() {
        ownLand(true);
        ownLandWithLayer();
        assertThat(realms.askWatch(player, VEIL)).isEqualTo(Entered.OK);
        assertThat(realm("enter test:land")).isEqualTo(english("watching"));
        assertThat(new RealmsApiService(realms).enter(player, "test:land")).isEqualTo(Entered.WATCHING);
        assertThat(realms.watching(player)).contains(VEIL);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aLayerInOwnLandHasPriorityInTheApiAndKeepsTheWayHome() {
        ownLand(true);
        catalog = new PlaceCatalog(
                catalog.places(),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of(new Realm(VEIL, "Veil", "test:land", Map.of(), true, false, false, Set.of(player))));
        page().act("reload");
        var api = new RealmsApiService(realms);
        api.enter(player, "test:land");
        assertThat(api.enter(player, VEIL)).isEqualTo(Entered.OK);
        assertThat(api.of(player)).contains(VEIL);
        assertThat(api.leave(player)).isTrue();
        assertThat(api.of(player)).contains("test:land");
        assertThat(points.get(player)).isEqualTo(HOME);
    }

    @Test
    void placeEnteringCanStillCancelOwnLandAfterRealmEntering() {
        ownLand(true);
        events.subscribe(net.ofatech.multiversaltale.domain.event.PlaceEntering.class, event -> event.cancel("sealed"));
        assertThat(travel.goToRealm(player, "test:land", place -> true).join()).isEqualTo(TripEnd.REFUSED);
        assertThat(travel.refusal(player)).contains("sealed");
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void ownLandEnterRefusesWhenPlayersMayEnterIsAbsent() {
        catalog = new PlaceFiles(Map.of("land.json", """
                {"id":"test:land","name":"land","realm":{},
                 "world":{"terrain":"Land","weather":"Land_Sky"}}
                """), folder, new RecordingLog()).load();
        page().act("reload");

        assertThat(realm("enter test:land")).isEqualTo(english("closed"));

        PlacesScreen screen = page();
        screen.act("choose:test:land");
        assertThat(screen.view().buttons())
                .extracting(PlacesView.Button::action)
                .doesNotContain("realm:enter");
    }

    @Test
    void ownLandPlacesGoStillNeedsTravelWhenTheSheetIsOpen() {
        ownLand(true);
        rights.remove(TRAVEL);

        assertThat(places("go test:land")).isEqualTo(ENGLISH.get("multiversaltale.travel.not_allowed"));
        realm("enter test:land");
        assertThat(ana.head.world()).isEqualTo("test_land");
    }

    @Test
    void ownLandLeaveWorksWithoutAnyPermission() {
        ownLand(true);
        realm("enter test:land");
        assertThat(ana.head.world()).isEqualTo("test_land");

        rights.clear();
        assertThat(realm("leave")).isEqualTo("");
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(messenger.textsTo(player)).contains(english("back"));
    }

    @Test
    void ownLandLeaveWithNoReturnPointGoesHome() {
        ownLand(true);
        ana.head = new Spot("test_land", 5, 60, 5);

        assertThat(realm("leave")).isEqualTo("");
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
        assertThat(messenger.textsTo(player)).contains(english("back"));
    }

    @Test
    void ownLandSheetRemovedWhileInsideSendsThePlayerHome() {
        ownLand(true);
        realm("enter test:land");
        assertThat(ana.head.world()).isEqualTo("test_land");
        assertThat(points.get(player)).isEqualTo(HOME);

        catalog = new PlaceCatalog(List.of(), List.of());
        page().act("reload");

        seconds(1);
        assertThat(ana.head).isEqualTo(HOME);
        seconds(1);
        assertThat(points).isEmpty();
    }

    @Test
    void aPlayerWithNoRecordedPlaceInARemovedWorldIsSentToTheMainWorld() {
        ownLand(true);
        realm("enter test:land");
        points.clear();

        catalog = new PlaceCatalog(List.of(), List.of());
        page().act("reload");

        seconds(1);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void realmUsageListsEvenAClosedLayer() {
        veil(false, false);

        assertThat(realm("")).contains(VEIL);
    }

    @Test
    void realmUsageListsOnlyEnterableOwnLand() {
        ownLand(false);

        assertThat(realms.offered(player, "default")).containsExactly("test:land2");
        assertThat(realm("")).contains("Realms you can enter: test:land2");
    }

    private void ownLandWithLayer() {
        catalog = new PlaceCatalog(
                catalog.places(),
                List.of(),
                List.of(),
                Optional.empty(),
                List.of(new Realm(VEIL, "Veil", SkyEvent.MAIN_WORLD, Map.of(), true, false, false, Set.of(player))));
        page().act("reload");
    }

    @Test
    void aHigherPriorityLayerAndOwnLandNeverShareARowOrAPublicPlace() {
        RecordingLog log = new RecordingLog();
        Places registered = Places.withoutOwners(new PlaceFiles(Map.of(), folder, log));
        PlaceService api = new PlaceService(registered, null, null, null, null);
        var land = api.register("land", 1, """
                {"id":"test:realm","name":"land","realm":{},
                 "world":{"terrain":"Land","weather":"Land_Sky"},
                 "orbit":{"around":"multiversaltale:earth"}}
                """);
        var layer = api.register("layer", 2, """
                {"id":"test:realm","name":"layer","place":false,"in":"multiversaltale:earth","realm":{}}
                """);
        catalog = registered.reload();
        PlacesScreen page = page();
        page.act("reload");

        assertThat(api.get("test:realm")).isEmpty();
        assertThat(page.view().places()).extracting(PlacesView.Row::id).containsExactly("test:realm");
        assertThat(status(page, "layer")).isEmpty();

        layer.close();
        catalog = registered.reload();
        page.act("reload");
        assertThat(api.list()).extracting(PlaceSheet::id).containsExactly("test:realm");
        assertThat(page.view().places()).extracting(PlacesView.Row::id).containsExactly("test:realm");
        assertThat(new WorldsService(registered, world -> true, skyClocks, new FakeSkyWorlds("default"), null, log)
                        .bodies())
                .isEmpty();
        land.close();
    }

    @Test
    void theCommandAloneOpensThePage() {
        assertThat(command.spec().name()).isEqualTo("places");
        assertThat(places("")).isEmpty();

        assertThat(opened).hasSize(1);
        assertThat(opened.getFirst().view().places())
                .extracting(PlacesView.Row::label)
                .containsExactly("Moon", "Open Space");
    }

    @Test
    void aPlaceThatCannotOpenSaysWhyAndOneThatIsOpeningSaysSo() {
        PlacesScreen page = page();
        opening = CompletableFuture.failedFuture(new IllegalStateException("there is no terrain file"));
        page.act("go");
        assertThat(status(page, "Moon")).isEqualTo("Unavailable: there is no terrain file");
        assertThat(page.view().note()).contains("Moon").contains("there is no terrain file");

        opening = new CompletableFuture<>();
        clock.now = clock.now.plusSeconds(10);
        page.act("go");
        assertThat(status(page, "Moon")).isEqualTo("Still opening");
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.travel.waiting"));

        opening.complete(null);
        assertThat(status(page, "Moon")).isEqualTo("You are here");
        assertThat(status(page, "Open Space")).isEmpty();
    }

    @Test
    void arrivingEndsThePageAndIsToldInTheChat() {
        PlacesScreen page = page();

        page.act("go");

        assertThat(ana.head.world()).isEqualTo("multiversaltale_moon");
        assertThat(page.view().done()).isTrue();
        assertThat(messenger.textsTo(player)).singleElement().asString().contains("Moon");
    }

    @ParameterizedTest
    @EnumSource(TripEnd.class)
    void everyEndOfATripHasItsOwnText(TripEnd end) {
        String key = "multiversaltale.travel." + end.name().toLowerCase(Locale.ROOT);
        for (String language : Lang.LANGUAGES) {
            Map<String, String> texts = Lang.read(language);
            assertThat(texts.get(key)).as(language + " " + key).isNotBlank();
            long sameText = java.util.Arrays.stream(TripEnd.values())
                    .filter(other -> texts.get(key)
                            .equals(texts.get(
                                    "multiversaltale.travel." + other.name().toLowerCase(Locale.ROOT))))
                    .count();
            assertThat(sameText).isEqualTo(1);
        }
    }

    @Test
    void rightsAreCheckedOnEveryClickAndNotOnlyWhenDrawn() {
        PlacesScreen page = page();
        assertThat(button(page, "go").enabled()).isTrue();
        assertThat(button(page, "reload").enabled()).isTrue();

        rights.clear();
        page.act("go");
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.travel.not_allowed"));
        assertThat(ana.head).isEqualTo(HOME);

        catalog = new PlaceCatalog(List.of(), List.of());
        page.act("reload");
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.places.reload.not_allowed"));
        assertThat(page.view().places()).hasSize(2);

        assertThat(button(page, "go").enabled()).isFalse();
        assertThat(page.view().buttons()).extracting(PlacesView.Button::action).doesNotContain("reload");
    }

    @Test
    void aPlayerWhoMayNotTravelReadsWhyGoIsGrey() {
        rights.clear();

        assertThat(page().view().note()).isEqualTo(ENGLISH.get("multiversaltale.travel.not_allowed"));
    }

    @Test
    void anUnknownActionDoesNothing() {
        PlacesScreen page = page();
        PlacesView before = page.view();

        page.act("choose:nowhere");
        page.act("dance");

        assertThat(page.view()).isEqualTo(before);
    }

    @Test
    void withoutProtectionItAsksFirst() {
        settings.speed(Danger.AIR, 1);
        settings.speed(Danger.PRESSURE, 1);

        assertThat(places("go moon")).contains("no air").contains("no pressure");
        assertThat(ana.head).isEqualTo(HOME);

        clock.now = clock.now.plusSeconds(31);
        assertThat(places("go moon")).contains("no air");
        assertThat(places("go open_space")).contains("no air");
        assertThat(places("go moon")).contains("no air");
        assertThat(ana.head).isEqualTo(HOME);

        clock.now = clock.now.plusSeconds(1);
        places("go moon");
        assertThat(ana.head.world()).isEqualTo("multiversaltale_moon");
    }

    @Test
    void aDoubleClickIsNotAnAnswerAndKeepsTheQuestionOpen() {
        settings.speed(Danger.AIR, 1);
        PlacesScreen page = page();

        page.act("go");
        clock.now = clock.now.plusMillis(999);
        page.act("go");
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(page.view().note()).contains("no air");

        clock.now = clock.now.plusSeconds(1);
        page.act("go");
        assertThat(ana.head.world()).isEqualTo("multiversaltale_moon");
    }

    @Test
    void aTripFromABlockAsksTheSameQuestionInTheChat() {
        settings.speed(Danger.AIR, 1);

        assertThat(module.travelFor(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.ASKED);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(messenger.textsTo(player)).singleElement().asString().contains("no air");

        stepAwayAndBack();
        assertThat(module.travelFor(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head.world()).isEqualTo("multiversaltale_moon");
        assertThat(messenger.textsTo(player)).as("arriving needs no words").hasSize(1);
    }

    @Test
    void standingInAPortalNeverAnswersAndDoesNotFloodTheChat() {
        settings.speed(Danger.AIR, 1);

        for (int i = 0; i < 100; i++) {
            module.travelFor(player, "multiversaltale:moon");
            clock.now = clock.now.plusMillis(100);
        }

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(messenger.textsTo(player)).hasSize(2);
        clock.now = clock.now.plusMillis(900);
        stepAwayAndBack();
        assertThat(module.travelFor(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void aDoubleUseStartsOneTripAndAsksNothingWhileItRuns() {
        settings.speed(Danger.AIR, 1);
        opening = new CompletableFuture<>();
        module.travelFor(player, "multiversaltale:moon");
        stepAwayAndBack();
        CompletableFuture<TripEnd> first = module.travelFor(player, "multiversaltale:moon");

        assertThat(module.travelFor(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.ALREADY_TRAVELLING);
        opening.complete(null);

        assertThat(first).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void thePermissionForOnePlaceOpensNoOther() {
        rights.clear();
        assertThat(module.travelFor(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.NOT_ALLOWED);

        rights.add("ofatech.multiversaltale.travel.multiversaltale.moon");
        PlacesScreen page = page();
        page.act("choose:" + SPACE);
        assertThat(button(page, "go").enabled()).isFalse();
        assertThat(module.travelFor(player, SPACE)).isCompletedWithValue(TripEnd.NOT_ALLOWED);
        page.act("choose:multiversaltale:moon");
        assertThat(button(page, "go").enabled()).isTrue();
        assertThat(module.travelFor(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void onlyAdminsSeeWhichPermissionAPlaceNeeds() {
        String permission = "ofatech.multiversaltale.travel.multiversaltale.moon";
        assertThat(details(page()).facts()).anyMatch(fact -> fact.contains(permission));

        rights.remove("ofatech.multiversaltale.reload");
        assertThat(details(page()).facts()).noneMatch(fact -> fact.contains(permission));
    }

    @Test
    void theWayBackAndEveryRefusalAreSaidToThePlayer() {
        assertThat(module.goBackFor(player)).isCompletedWithValue(TripEnd.NOT_AWAY);
        assertThat(module.travelFor(player, "test:nowhere")).isCompletedWithValue(TripEnd.UNKNOWN_PLACE);
        fighting = true;
        assertThat(module.travelFor(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.IN_FIGHT);
        assertThat(messenger.textsTo(player))
                .containsExactly(
                        ENGLISH.get("multiversaltale.travel.not_away"),
                        ENGLISH.get("multiversaltale.travel.unknown_place"),
                        ENGLISH.get("multiversaltale.travel.in_fight"));

        fighting = false;
        module.travelFor(player, "multiversaltale:moon");
        clock.now = clock.now.plusSeconds(10);
        assertThat(module.goBackFor(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void otherModsTravelAndGoBackThroughTheApi() {
        points.put(player, HOME);
        PlaceService api = new PlaceService(null, null, null, null, module);

        assertThat(api.travel(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isNotEqualTo(HOME);
        clock.now = clock.now.plusSeconds(10);
        assertThat(api.goBack(player)).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aBodyThatTakesNobodyInSaysWhy() {
        rights.clear();

        module.bodyClosed(player, "multiversaltale:moon", true);
        assertThat(module.land(player, "multiversaltale:moon")).isCompletedWithValue(false);

        String moon = ENGLISH.get("multiversaltale.places.moon.name");
        assertThat(messenger.textsTo(player))
                .containsExactly(moon + " is not available right now", "You may not land on " + moon);
    }

    @Test
    void howOftenABlockCallsNeverMakesStandingStillAnAnswer() {
        settings.speed(Danger.AIR, 1);

        for (int pause : new int[] {0, 2, 5, 20, 29, 31, 2}) {
            clock.now = clock.now.plusSeconds(pause);
            assertThat(module.travelFor(player, MOON)).as("after " + pause).isCompletedWithValue(TripEnd.ASKED);
        }
        ana.head = new Spot("default", 2.5, 64, 2);
        clock.now = clock.now.plusSeconds(2);
        assertThat(module.travelFor(player, MOON)).as("a step is not leaving").isCompletedWithValue(TripEnd.ASKED);
    }

    @Test
    void aBlockIsAnsweredByLeavingAndComingBack() {
        settings.speed(Danger.AIR, 1);
        module.travelFor(player, MOON);

        stepAwayAndBack();

        assertThat(module.travelFor(player, MOON)).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void aBlockIsAnsweredByATryFromSomewhereElse() {
        settings.speed(Danger.AIR, 1);
        module.travelFor(player, MOON);
        clock.now = clock.now.plusSeconds(2);
        ana.head = new Spot("default", 1, 64, 6);

        assertThat(module.travelFor(player, MOON)).isCompletedWithValue(TripEnd.ARRIVED);
    }

    @Test
    void goOnThePageStillAnswersWhatABlockAsked() {
        settings.speed(Danger.AIR, 1);
        module.travelFor(player, MOON);
        clock.now = clock.now.plusSeconds(2);

        assertThat(places("go moon")).isEmpty();
        assertThat(ana.head.world()).isNotEqualTo("default");
    }

    @Test
    void theNamesOfTheDangersAreOnlyLookedUpForTheQuestion() {
        settings.speed(Danger.AIR, 1);
        rights.clear();
        translated.clear();

        module.travelFor(player, MOON);

        assertThat(translated).doesNotContain(Danger.AIR.title());
    }

    @Test
    void nothingIsSaidToAPlayerWhoLeft() {
        opening = new CompletableFuture<>();
        module.travelFor(player, MOON);

        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));

        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.travel.waiting"));
    }

    @Test
    void aPlayerWhoLeavesDuringABlockTripIsNotMovedAndNoPointStays() {
        opening = new CompletableFuture<>();
        CompletableFuture<TripEnd> trip = module.travelFor(player, MOON);

        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
        opening.complete(null);

        assertThat(trip).isCompletedWithValue(TripEnd.LEFT);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void aPlayerWhoDiesDuringABlockTripIsNotMovedAndNoPointStays() {
        opening = new CompletableFuture<>();
        CompletableFuture<TripEnd> trip = module.travelFor(player, MOON);

        ana.dead = true;
        opening.complete(null);
        seconds(1);

        assertThat(trip).isCompletedWithValue(TripEnd.FAILED);
        assertThat(ana.head).isEqualTo(HOME);
        assertThat(points).isEmpty();
    }

    @Test
    void aPlayerWhoChangesWorldDuringABlockTripReturnsToWhereTheyLeftFrom() {
        opening = new CompletableFuture<>();
        CompletableFuture<TripEnd> trip = module.travelFor(player, MOON);
        Spot elsewhere = new Spot("other", 5, 64, 5);

        ana.head = elsewhere;
        opening.complete(null);

        assertThat(trip).isCompletedWithValue(TripEnd.ARRIVED);
        assertThat(points).containsEntry(player, elsewhere);
    }

    @Test
    void aTripThatEndsInAnErrorIsSaidToThePlayer() {
        moveFails = true;

        assertThat(module.travelFor(player, MOON)).isCompletedWithValue(TripEnd.FAILED);

        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.travel.failed"));
    }

    @Test
    void aBlockIsNotAnsweredBeforeThereWasTimeToRead() {
        settings.speed(Danger.AIR, 1);
        module.travelFor(player, MOON);
        ana.head = new Spot("default", 1, 64, 6);

        assertThat(module.travelFor(player, MOON)).isCompletedWithValue(TripEnd.ASKED);
        assertThat(messenger.textsTo(player).getFirst()).contains("step away and come back", "/places go Moon");
    }

    @Test
    void theHeightOfTheBodyIsNotPartOfTheWayWalked() {
        eyes = 1.6;
        settings.speed(Danger.AIR, 1);
        module.travelFor(player, MOON);
        Spot here = ana.head;
        ana.head = new Spot(here.world(), here.x() + 2.6, here.y(), here.z());
        seconds(1);
        ana.head = here;
        clock.now = clock.now.plusSeconds(2);

        assertThat(module.travelFor(player, MOON)).isCompletedWithValue(TripEnd.ASKED);
    }

    private void stepAwayAndBack() {
        Spot here = ana.head;
        ana.head = new Spot(here.world(), here.x() + 10, here.y(), here.z());
        seconds(1);
        clock.now = clock.now.plusSeconds(1);
        ana.head = here;
        seconds(1);
    }

    @Test
    void aPlayerWhoMayNotTravelIsNotAskedAboutDangers() {
        settings.speed(Danger.AIR, 1);
        rights.clear();

        assertThat(module.travelFor(player, "multiversaltale:moon")).isCompletedWithValue(TripEnd.NOT_ALLOWED);
    }

    @Test
    void aQuestionAboutOnePlaceIsNoAnswerForAnother() {
        settings.speed(Danger.AIR, 1);
        module.travelFor(player, "multiversaltale:moon");
        clock.now = clock.now.plusSeconds(2);

        assertThat(module.travelFor(player, SPACE)).isCompletedWithValue(TripEnd.ASKED);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aBlockTripThatHasToWaitSaysSo() {
        opening = new CompletableFuture<>();

        module.travelFor(player, "multiversaltale:moon");

        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.travel.waiting"));
    }

    @Test
    void aSuitOrSwitchedOffDangersNeedNoQuestion() {
        settings.speed(Danger.AIR, 1);
        ana.suit = Optional.of(Suit.basic(600));
        seconds(1);

        places("go moon");

        assertThat(ana.head.world()).isEqualTo("multiversaltale_moon");
    }

    @Test
    void thePageListsTheDangersThisPlayerIsNotProtectedFrom() {
        PlacesScreen page = page();
        assertThat(details(page).dangers())
                .contains("no air")
                .contains("no pressure")
                .contains("cold")
                .contains("heat")
                .contains("off on this server");

        settings.speed(Danger.AIR, 1);
        assertThat(details(page).dangers()).contains("no air,");

        ana.suit = Optional.of(Suit.basic(600));
        seconds(1);
        assertThat(details(page).dangers()).isEqualTo(ENGLISH.get("multiversaltale.places.dangers.none"));
    }

    @Test
    void aDangerThisPlayerStandsUpToDifferentlyIsMarkedAndNotHidden() {
        settings.speed(Danger.AIR, 1);
        settings.speed(Danger.PRESSURE, 1);
        settings.speed(Danger.COLD, 1);
        ratings.put(Danger.AIR.id(), Rating.IMMUNE);
        ratings.put(Danger.PRESSURE.id(), Rating.STRONGER);
        ratings.put(Danger.COLD.id(), Rating.RESISTANT);
        ratings.put(Danger.HEAT.id(), Rating.WEAK);

        assertThat(details(page()).dangers())
                .contains("no air (immune)")
                .contains("no pressure (stronger)")
                .contains("cold (resistant)")
                .contains("heat (weak) (off on this server)");
    }

    @Test
    void theMoonsPageSaysWhatItsGravityDoes() {
        PlacesScreen page = page();
        assertThat(details(page).facts()).contains("Higher jumps, normal falling");

        settings.realism = Realism.OFF;
        assertThat(details(page()).facts()).doesNotContain("Higher jumps, normal falling");
    }

    private RadiationPace radiationPace;

    @Test
    void radiationShowsTheGameRateOfTodayBesideTheRealOneAndNoneWhereUnknown() {
        double[] pace = {10};
        radiationPace = rate -> rate * pace[0];
        catalog = new PlaceCatalog(List.of(moon(nasa(0.67)), space()), List.of());
        start();

        assertThat(details(page()).facts())
                .contains("Radiation: 0.67 mSv/day (nssdc.gsfc.nasa.gov), 6.7 mSv per hour played in game");
        pace[0] = 20;
        PlacesScreen page = page();
        assertThat(details(page).facts())
                .contains("Radiation: 0.67 mSv/day (nssdc.gsfc.nasa.gov), 13.4 mSv per hour played in game");
        page.act("choose:" + SPACE);
        assertThat(details(page).facts()).contains("Radiation: unknown");
    }

    @Test
    void factsShowUnitSourceRulesAndUnknowns() {
        PlacesScreen page = page();

        assertThat(details(page).facts())
                .contains("Gravity: 1.62 m/s2 (nssdc.gsfc.nasa.gov)")
                .contains("Pressure: 3.0e-10 Pa (nssdc.gsfc.nasa.gov)")
                .contains("Lowest temperature: -178 C (nssdc.gsfc.nasa.gov)")
                .contains("Radiation: unknown");

        page.act("choose:" + SPACE);
        assertThat(details(page).title()).isEqualTo("Open Space");
        assertThat(details(page).facts()).contains("Pressure: 0 Pa (our own rule)");
        assertThat(details(page).facts()).contains("Sunlight: 1361 W/m2 (set by this server)");
    }

    @Test
    void nasaIsCreditedOnThePageAndInTheCommandWithoutAnEndorsement() {
        assertThat(page().view().credit()).contains("NASA").contains("does not endorse");
        assertThat(places("info moon"))
                .contains("Gravity: 1.62 m/s2")
                .contains("NASA")
                .contains("does not endorse");
    }

    @Test
    void theCommandRunsTheSkyOfTheWorld() {
        assertThat(places("sky")).isEqualTo(ENGLISH.get("multiversaltale.sky.none"));
        assertThat(places("sky start falling stars")).isEqualTo(ENGLISH.get("multiversaltale.sky.not_allowed"));
        assertThat(places("sky dance")).isEqualTo(ENGLISH.get("multiversaltale.sky.usage"));

        rights.add(SkyRunner.RUN);

        assertThat(places("sky stop")).isEqualTo(ENGLISH.get("multiversaltale.sky.nothing"));
    }

    @Test
    void thePageAnswersTheSkyButtons() {
        PlacesScreen page = page();

        page.act("sky:stop:");
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.sky.not_allowed"));

        page.act("sky:start:test:hand");
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.sky.not_allowed"));
    }

    @Test
    void thePageStartsAndStopsAnEventForWhoMay() {
        rights.add(SkyRunner.RUN);
        new net.ofatech.multiversaltale.application.sky.SkyService(skies, skyRunner)
                .addEvent(
                        "test",
                        0,
                        SkyEvent.builder("test:hand", "Falling stars", SkyMoment.NEVER)
                                .minutes(600)
                                .build());
        skyRunner.start(context);
        skyClocks.times.put("default", SkyModel.time(2.5));
        skyClocks.main = SkyModel.time(2.5);
        PlacesScreen page = page();

        page.act("sky:start:test:hand");
        assertThat(page.view().note()).isEqualTo("Falling stars started.");
        skyClocks.main = SkyModel.time(2.51);
        ((FakeScheduler) context.scheduler()).runAll();
        assertThat(skyRunner.now("default")).map(now -> now.event().id()).contains("test:hand");

        page.act("sky:stop:" + "test:other@0");
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.sky.nothing"));

        page.act(page.view().buttons().stream()
                .map(button -> button.action())
                .filter(action -> action.startsWith("sky:stop:"))
                .findFirst()
                .orElse("no stop button"));
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.sky.stopped"));
    }

    @Test
    void theCommandStartsAnEventByEventId() {
        rights.add(SkyRunner.RUN);
        new net.ofatech.multiversaltale.application.sky.SkyService(skies, skyRunner)
                .addEvent(
                        "test",
                        0,
                        SkyEvent.builder("test:hand", "Falling stars", SkyMoment.NEVER)
                                .minutes(600)
                                .build());
        skyRunner.start(context);
        skyClocks.times.put("default", SkyModel.time(2.5));
        skyClocks.main = SkyModel.time(2.5);

        assertThat(places("sky start --event=test:hand")).isEqualTo("Falling stars started.");
        skyClocks.main = SkyModel.time(2.51);
        ((FakeScheduler) context.scheduler()).runAll();
        assertThat(skyRunner.now("default")).map(now -> now.event().id()).contains("test:hand");
    }

    @Test
    void theCommandTakesShortNamesAndRefusesOthers() {
        assertThat(places("info Open Space")).startsWith("Open Space");
        assertThat(places("info " + MOON)).startsWith("Moon");
        assertThat(places("info mars")).isEqualTo(ENGLISH.get("multiversaltale.travel.unknown_place"));
        assertThat(places("go mars")).isEqualTo(ENGLISH.get("multiversaltale.travel.unknown_place"));
        assertThat(places("dance")).isEqualTo(ENGLISH.get("multiversaltale.places.usage"));
    }

    @Test
    void goingBackIsFreeAndRefusedInAFight() {
        assertThat(button(page(), "back").enabled()).isFalse();
        places("go moon");
        seconds(1);
        clock.now = clock.now.plusSeconds(60);
        rights.clear();
        PlacesScreen page = page();
        assertThat(button(page, "back").enabled()).isTrue();

        fighting = true;
        page.act("back");
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.travel.in_fight"));

        fighting = false;
        page.act("back");
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void reloadReadsTheSheetsAgainAndTellsTheProblems() {
        catalog =
                new PlaceCatalog(List.of(space()), List.of(new PlaceCatalog.Problem("moon.json", "gravity is wrong")));

        assertThat(places("reload")).contains("1").contains("moon.json: gravity is wrong");

        assertThat(page().view().places()).extracting(PlacesView.Row::label).containsExactly("Open Space");
    }

    @Test
    void reloadReadsTheSkyFilesTooButOnlyForThoseWhoMay() {
        rights.remove(RELOAD);
        places("reload");
        assertThat(skyFiles.reads).isZero();

        rights.add(RELOAD);
        places("reload");
        assertThat(skyFiles.reads).isEqualTo(1);
    }

    @Test
    void aPageWhoseChosenPlaceIsGoneShowsAnotherOne() {
        PlacesScreen page = page();
        catalog = new PlaceCatalog(List.of(space()), List.of());
        page.act("reload");
        assertThat(details(page).title()).isEqualTo("Open Space");

        catalog = new PlaceCatalog(List.of(), List.of());
        page.act("reload");
        assertThat(page.view().details()).isEmpty();
        page.act("go");
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void theSliderCountsAsHeldFromNinetyFive() {
        assertThat(PlacesScreen.heldAtEnd(null)).isFalse();
        assertThat(PlacesScreen.heldAtEnd(94.9f)).isFalse();
        assertThat(PlacesScreen.heldAtEnd(95f)).isTrue();
    }

    @Test
    void holdingForThreeSecondsGivesUp() {
        strand();
        PlacesScreen page = page();
        assertThat(page.view().canGiveUp()).isTrue();

        page.hold(true);
        clock.now = clock.now.plus(Duration.ofMillis(1500));
        page.hold(true);
        clock.now = clock.now.plus(Duration.ofMillis(1500));
        seconds(1);
        assertThat(ana.deaths).isZero();
        page.release();
        seconds(1);

        assertThat(ana.deaths).isEqualTo(1);
    }

    @Test
    void lettingGoTooEarlyOrSlidingBackDoesNotGiveUp() {
        strand();
        PlacesScreen page = page();

        page.release();
        page.hold(true);
        clock.now = clock.now.plus(Duration.ofMillis(2900));
        page.release();
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.places.hold.too_short"));

        page.hold(true);
        clock.now = clock.now.plusSeconds(2);
        page.hold(false);
        page.hold(true);
        clock.now = clock.now.plusSeconds(2);
        page.release();
        page.release();
        seconds(1);

        assertThat(ana.deaths).isZero();
    }

    @Test
    void aHoldThatRanTooLongIsNeverCalledTooShort() {
        strand();
        PlacesScreen page = page();
        for (boolean toldFirst : new boolean[] {false, true}) {
            page.hold(true);
            clock.now = clock.now.plusSeconds(7);
            if (toldFirst) {
                seconds(1);
            }
            page.hold(true);
            page.release();

            assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.places.hold.too_long"));
        }
        page.hold(true);
        clock.now = clock.now.plusSeconds(7);
        page.hold(true);
        clock.now = clock.now.plusSeconds(4);
        page.release();
        seconds(1);
        assertThat(ana.deaths).isZero();
    }

    @Test
    void aHoldWhoseEndNeverCameIsForgotten() {
        strand();
        PlacesScreen page = page();
        List<PlacesView> drawn = new ArrayList<>();
        page.onChange(drawn::add);
        page.hold(true);
        clock.now = clock.now.plusSeconds(5);
        seconds(1);
        assertThat(drawn).isEmpty();

        clock.now = clock.now.plusSeconds(1);
        seconds(1);
        assertThat(drawn)
                .singleElement()
                .extracting(PlacesView::note)
                .isEqualTo(ENGLISH.get("multiversaltale.places.hold.too_long"));

        page.release();
        page.hold(true);
        page.release();
        seconds(1);
        assertThat(ana.deaths).isZero();
    }

    @Test
    void aShortTouchAfterALostHoldIsShortEvenBeforeTheNextRedraw() {
        strand();
        PlacesScreen page = page();
        page.hold(true);
        clock.now = clock.now.plusSeconds(7);

        page.hold(true);
        page.release();
        seconds(1);

        assertThat(ana.deaths).isZero();
    }

    @Test
    void aReleaseThatComesTooLateDoesNotGiveUp() {
        strand();
        PlacesScreen page = page();
        page.hold(true);
        clock.now = clock.now.plusSeconds(6);

        page.release();
        seconds(1);

        assertThat(ana.deaths).isZero();
    }

    @Test
    void aNewHoldAfterALostOneCountsFromItsOwnStart() {
        strand();
        PlacesScreen page = page();
        page.hold(true);
        clock.now = clock.now.plusSeconds(7);

        page.hold(false);
        page.hold(true);
        clock.now = clock.now.plusSeconds(3);
        page.release();
        seconds(1);

        assertThat(ana.deaths).isEqualTo(1);
    }

    @Test
    void anyOtherClickEndsTheHold() {
        strand();
        PlacesScreen page = page();
        page.hold(true);
        clock.now = clock.now.plusSeconds(4);

        page.act("auto");
        page.release();
        seconds(1);

        assertThat(ana.deaths).isZero();
    }

    @Test
    void aFightThatStartsDuringTheHoldRefusesIt() {
        strand();
        PlacesScreen page = page();
        page.hold(true);
        clock.now = clock.now.plusSeconds(4);
        fighting = true;

        page.release();
        fighting = false;
        seconds(1);

        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.space.giveup.in_fight"));
        assertThat(ana.deaths).isZero();
    }

    @Test
    void givingUpIsNotOfferedOrDoneUnlessStranded() {
        PlacesScreen page = page();
        assertThat(page.view().canGiveUp()).isFalse();

        page.hold(true);
        clock.now = clock.now.plusSeconds(4);
        page.release();
        seconds(1);

        assertThat(ana.deaths).isZero();
    }

    private net.ofatech.multiversaltale.domain.ports.game.SpaceScreen spacePage() {
        space("");
        return spaceScreens.getLast();
    }

    @Test
    void theSpacePageShowsTheWaysOutOnlyWhileStranded() {
        points.put(player, HOME);
        var page = spacePage();
        assertThat(page.view().ways()).isEmpty();

        strand();
        var ways = page.view().ways().orElseThrow();
        assertThat(ways.group()).isEmpty();
        assertThat(ways.near().label()).isEqualTo(ENGLISH.get("multiversaltale.places.call.near"));
        assertThat(ways.goBack().orElseThrow().enabled()).isFalse();

        group = Set.of(new PlayerId(java.util.UUID.randomUUID()));
        seconds(600);
        ways = page.view().ways().orElseThrow();
        assertThat(ways.group()).isPresent();
        assertThat(ways.goBack().orElseThrow().enabled()).isTrue();
    }

    @Test
    void theSpacePageCallsAsTheCommandDoes() {
        group = Set.of(player, friend.player());
        strand();
        var page = spacePage();
        messenger.sent.clear();

        // The friend is in the group and not near: only the group call reaches them.
        page.act("call:near");
        assertThat(called).isEmpty();
        page.act("call:group");

        assertThat(called).containsExactly(friend.player());
        assertThat(messenger.sent).hasSize(2);
    }

    @Test
    void theSpacePageReturnWaitsAndThenTakesThemBack() {
        points.put(player, HOME);
        strand();
        var page = spacePage();
        messenger.sent.clear();

        page.act("return");
        assertThat(messenger.sent.toString()).contains("10 min");
        assertThat(ana.head.world()).isEqualTo("multiversaltale_open_space");

        seconds(600);
        page.act("return");
        assertThat(ana.head.world()).isEqualTo(HOME.world());
    }

    @Test
    void theSpacePageSliderGivesUpOnlyWhenHeldThreeSeconds() {
        strand();
        var page = spacePage();
        page.hold(true);
        clock.now = clock.now.plusSeconds(2);
        page.release();
        seconds(1);
        assertThat(ana.deaths).isZero();

        page.hold(true);
        clock.now = clock.now.plusSeconds(3);
        page.release();
        seconds(1);
        assertThat(ana.deaths).isEqualTo(1);
    }

    @Test
    void aLostHoldOnTheSpacePagePutsTheSliderBack() {
        strand();
        var page = spacePage();
        List<net.ofatech.multiversaltale.domain.model.space.SpaceView> drawn = new ArrayList<>();
        page.onChange(drawn::add);
        page.hold(true);
        clock.now = clock.now.plusSeconds(5);
        seconds(1);
        assertThat(drawn).isEmpty();

        clock.now = clock.now.plusSeconds(1);
        seconds(1);
        assertThat(drawn).singleElement().matches(view -> view.letGo());
    }

    @Test
    void theSpacePageShowsTheLastAnswerOnItsOwnLine() {
        points.put(player, HOME);
        strand();
        var page = spacePage();
        messenger.sent.clear();
        assertThat(page.view().note()).isEmpty();

        // Chat keeps the commands to try; the page has them as buttons.
        page.act("call:near");
        assertThat(page.view().note()).isEqualTo("Nobody got your call");
        assertThat(messenger.sent.toString()).contains("/space call group");

        page.act("return");
        assertThat(page.view().note()).contains("10 min");

        page.hold(true);
        clock.now = clock.now.plusSeconds(1);
        page.release();
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.places.hold.too_short"));
    }

    @Test
    void aClosedSpacePageDoesNothing() {
        points.put(player, HOME);
        strand();
        var page = spacePage();
        seconds(600);
        page.closed();
        messenger.sent.clear();

        page.act("call:near");
        page.act("return");
        page.hold(true);
        clock.now = clock.now.plusSeconds(3);
        page.release();
        seconds(1);

        assertThat(messenger.sent).isEmpty();
        assertThat(ana.head.world()).isEqualTo("multiversaltale_open_space");
        assertThat(ana.deaths).isZero();
    }

    @Test
    void aTripToOpenSpaceStartsAtRest() {
        for (Spot start : List.of(HOME, ON_THE_MOON)) {
            ana.head = start;
            clock.now = clock.now.plusSeconds(31);
            places("go open_space");
            assertThat(ana.head.world()).isEqualTo("multiversaltale_open_space");
            floater.world = ana.head.world();
            floater.position = new Vec(ana.head.x(), ana.head.y() - 256, ana.head.z());
            floater.ownSpeed = new Vec(0, -129, 0);
            tick.take(floater, 1 / 30.0);

            assertThat(floater.moving).isEqualTo(Vec.ZERO);

            floater.world = "test";
            floater.canFloat = false;
            tick.take(floater, 1 / 30.0);
            floater.canFloat = true;
        }
    }

    @Test
    void aSurvivorGoesBackAfterTheWaitAlsoWhileStranded() {
        points.put(player, HOME);
        strand();
        seconds(589);
        PlacesScreen page = page();
        assertThat(page.view().survivorReturn().orElseThrow().enabled()).isFalse();
        page.act("return");
        assertThat(page.view().note()).contains("1 min");
        assertThat(ana.head.world()).isEqualTo("multiversaltale_open_space");

        seconds(1);
        assertThat(page.view().survivorReturn().orElseThrow().enabled()).isTrue();
        page.act("return");

        assertThat(ana.head).isEqualTo(HOME);
        assertThat(ana.deaths).isZero();
        assertThat(page.view().done()).isTrue();
        assertThat(messenger.textsTo(player)).containsExactly(ENGLISH.get("multiversaltale.travel.returned"));
    }

    @Test
    void theCommandDoesTheSameAsTheButton() {
        points.put(player, HOME);
        assertThat(space("return")).isEqualTo(ENGLISH.get("multiversaltale.travel.not_in_space"));
        strand();
        assertThat(space("return")).contains("10 min");

        seconds(590);
        assertThat(space(" Return ")).isEmpty();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void otherModsBringASurvivorHomeThroughTheApi() {
        points.put(player, HOME);
        strand();
        seconds(590);

        assertThat(new SpaceApiService(null, null, null, null, null, module).returnHome(player))
                .isEmpty();
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void theApiBringsNobodyHomeWhomTheCommandWouldRefuse() {
        SpaceApiService api = new SpaceApiService(null, null, null, null, null, module);
        points.put(player, HOME);
        strand();
        seconds(589);
        assertThat(api.returnHome(player)).contains("1 min");
        seconds(1);
        fighting = true;
        assertThat(api.returnHome(player)).isEqualTo(ENGLISH.get("multiversaltale.travel.in_fight"));

        assertThat(ana.head.world()).isEqualTo("multiversaltale_open_space");
    }

    @Test
    void theAdminSetsTheWait() {
        settings.survivorWait = 1;
        strand();
        seconds(49);
        assertThat(space("return")).contains("1 min");

        seconds(1);
        assertThat(space("return")).isEmpty();
    }

    @Test
    void theWaitCountsOnlyOnlineAndSurvivesARestart() {
        strand();
        seconds(290);
        events.publish(new PlayerLeft(new PlayerInfo(player, "Ana")));
        clock.now = clock.now.plusSeconds(3600);
        turns.clear();
        start();

        assertThat(space("return")).contains("5 min");
        seconds(299);
        assertThat(space("return")).isEmpty();
    }

    @Test
    void deathAndLeavingSpaceStartTheWaitAgain() {
        strand();
        seconds(590);
        ana.dead = true;
        seconds(1);
        ana.dead = false;
        seconds(1);
        assertThat(space("return")).contains("10 min");

        seconds(599);
        ana.head = new Spot("multiversaltale_moon", 0, 100, 0);
        seconds(1);
        assertThat(space("return")).isEqualTo(ENGLISH.get("multiversaltale.travel.not_in_space"));
        ana.head = new Spot("multiversaltale_open_space", 0, 0, 0);
        seconds(1);
        assertThat(space("return")).contains("10 min");
    }

    @Test
    void spaceWithNoActionOpensTheSpacePageOnceForThePlayer() {
        assertThat(space("")).isEmpty();
        assertThat(spaceOpened).containsExactly(player);
    }

    @Test
    void aSurvivorDoesNotLeaveAFight() {
        strand();
        seconds(590);
        fighting = true;
        assertThat(space("return")).isEqualTo(ENGLISH.get("multiversaltale.travel.in_fight"));

        fighting = false;
        assertThat(space("return")).isEmpty();
    }

    @Test
    void theReturnIsShownOnlyInSpaceAndRedrawnOncePerMinute() {
        assertThat(page().view().survivorReturn()).isEmpty();
        strand();
        PlacesScreen page = page();
        assertThat(page.view().canGiveUp()).isTrue();
        List<PlacesView> drawn = new ArrayList<>();
        page.onChange(drawn::add);

        seconds(120);

        assertThat(drawn).hasSize(2);
    }

    @Test
    void aWaitThatCannotBeReadStartsAgain() {
        data.put(player, "space.waited", "soon");
        strand();
        assertThat(space("return")).contains("10 min");
    }

    @Test
    void callsAreOfferedWhileFloatingAndTheGroupOnlyIfThereIsOne() {
        PlacesScreen page = page();
        assertThat(actions(page)).doesNotContain("call:near", "call:group").contains("auto");

        strand();
        friend.head = ana.head;
        seconds(1);
        assertThat(actions(page)).contains("call:near").doesNotContain("call:group");

        group = Set.of(player, friend.player());
        assertThat(actions(page)).contains("call:near", "call:group");
        page.act("call:group");
        assertThat(called).containsExactly(friend.player());
        assertThat(page.view().note()).isEqualTo(ENGLISH.get("multiversaltale.space.call.sent"));
    }

    @Test
    void theAutomaticCallCanBeSwitchedAndShowsWhatIsChosen() {
        PlacesScreen page = page();
        assertThat(button(page, "auto").label()).isEqualTo(ENGLISH.get("multiversaltale.places.auto.on"));

        page.act("auto");
        assertThat(button(page, "auto").label()).isEqualTo(ENGLISH.get("multiversaltale.places.auto.off"));

        page.act("auto");
        assertThat(button(page, "auto").label()).isEqualTo(ENGLISH.get("multiversaltale.places.auto.on"));
    }

    @Test
    void anOpenPageIsRedrawnOnlyWhenSomethingChangedAndNeverDuringAHold() {
        PlacesScreen page = page();
        List<PlacesView> drawn = new ArrayList<>();
        page.onChange(drawn::add);
        seconds(3);
        assertThat(drawn).isEmpty();

        rights.clear();
        seconds(3);
        assertThat(drawn).hasSize(1);

        page.hold(true);
        rights.add(TRAVEL);
        seconds(3);
        assertThat(drawn).hasSize(1);

        page.release();
        page.closed();
        rights.clear();
        seconds(3);
        assertThat(drawn).hasSize(1);
    }

    @Test
    void aBodyNobodyCanGoToShowsItsFactsAndNoTrip() {
        catalog = new PlaceCatalog(
                List.of(moon()),
                List.of(new SkyBody(
                        "test:giant",
                        "Giant",
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        Optional.empty(),
                        Optional.empty(),
                        Map.of(),
                        new SkyBody.Surface(
                                new Fact.Known<>(25.92, "", Optional.empty(), true),
                                new Fact.Unknown<>("?"),
                                new Fact.Unknown<>("?"),
                                new Fact.Unknown<>("?"),
                                new Fact.Unknown<>("?")))),
                List.of());
        PlacesScreen screen = page();
        screen.act("reload");

        screen.act("choose:test:giant");
        PlacesView view = screen.view();

        assertThat(view.places()).anyMatch(row -> row.id().equals("test:giant") && row.chosen());
        assertThat(view.details().orElseThrow().title()).isEqualTo("giant");
        assertThat(view.details().orElseThrow().facts().getFirst()).contains("25.92 m/s2");
        assertThat(view.details().orElseThrow().dangers()).contains("nobody can go there");
        assertThat(view.buttons())
                .filteredOn(button -> button.action().equals("go"))
                .singleElement()
                .matches(button -> !button.enabled());
        screen.act("go");
        assertThat(screen.view().done()).isFalse();
        assertThat(ana.head).isEqualTo(HOME);
    }

    private PlacesScreen page() {
        places("");
        return opened.getLast();
    }

    private String places(String words) {
        return command.execute(words(words)).value().text().orElse("");
    }

    private String space(String words) {
        return spaceCommand.execute(words(words)).value().text().orElse("");
    }

    private CommandContext words(String words) {
        return new CommandContext() {
            @Override
            public CommandSender sender() {
                return CommandSender.of(new PlayerInfo(player, "Ana"));
            }

            @Override
            public Optional<Object> arg(String name) {
                return words.isEmpty() ? Optional.empty() : Optional.of(words);
            }
        };
    }

    private static String status(PlacesScreen page, String label) {
        return page.view().places().stream()
                .filter(row -> row.label().equals(label))
                .findFirst()
                .orElseThrow()
                .status();
    }

    private static PlacesView.Details details(PlacesScreen page) {
        return page.view().details().orElseThrow();
    }

    private static List<String> actions(PlacesScreen page) {
        return page.view().buttons().stream().map(PlacesView.Button::action).toList();
    }

    private static PlacesView.Button button(PlacesScreen page, String action) {
        return page.view().buttons().stream()
                .filter(button -> button.action().equals(action))
                .findFirst()
                .orElseThrow();
    }

    private void strand() {
        ana.head = new Spot("multiversaltale_open_space", 0, 0, 0);
        floater.world = ana.head.world();
        tick.take(floater, 1 / 30.0);
        seconds(10);
    }

    private void seconds(int count) {
        for (int i = 0; i < count; i++) {
            turns.forEach(turn -> turn.accept(ana));
            turns.forEach(turn -> turn.accept(friend));
        }
    }

    @Test
    void aPlayerRespawnedInsideTheMoonInOpenSpaceGoesStraightHomeAndDoesNotLand() {
        PlaceSheet bare = space();
        catalog = new PlaceCatalog(
                List.of(
                        moon(),
                        new PlaceSheet(
                                bare.id(),
                                bare.name(),
                                bare.terrain(),
                                bare.weather(),
                                bare.gravity(),
                                bare.pressure(),
                                bare.air(),
                                bare.temperatureMin(),
                                bare.temperatureMax(),
                                bare.sunlight(),
                                bare.dayLength(),
                                bare.radiation(),
                                true,
                                List.of(new Body(MOON, new Vec(0, 0, 0), 64)))),
                List.of());
        places("reload");
        // Open space has no spawn of its own, so Hytale respawns a dead player at its origin.
        floater.world = "multiversaltale_open_space";
        floater.position = new Vec(0, 0, 0);
        ana.head = new Spot(floater.world, 0, 0, 0);
        revivals.forEach(revived -> revived.accept(player));

        for (int i = 0; i < 90; i++) {
            tick.take(floater, 1 / 30.0);
        }
        assertThat(ana.head.world()).isEqualTo("multiversaltale_open_space");

        seconds(1);
        assertThat(ana.head).isEqualTo(HOME);
    }

    @Test
    void aDriftingPlayerThatReachesTheMoonStandsOnItsEntrance() {
        PlaceSheet bare = space();
        catalog = new PlaceCatalog(
                List.of(
                        moon(),
                        new PlaceSheet(
                                bare.id(),
                                bare.name(),
                                bare.terrain(),
                                bare.weather(),
                                bare.gravity(),
                                bare.pressure(),
                                bare.air(),
                                bare.temperatureMin(),
                                bare.temperatureMax(),
                                bare.sunlight(),
                                bare.dayLength(),
                                bare.radiation(),
                                true,
                                List.of(new Body(MOON, new Vec(10_000, 0, 0), 64)))),
                List.of());
        places("reload");
        floater.world = "multiversaltale_open_space";
        floater.position = new Vec(9_940, 0, 0);
        ana.head = new Spot(floater.world, 9_940, 0, 0);
        tick.take(floater, 1 / 30.0);

        for (int i = 0; i < 90; i++) {
            tick.take(floater, 1 / 30.0);
        }

        assertThat(ana.head).isEqualTo(new Spot("multiversaltale_moon", 0, 100, 0));
    }

    @Test
    void aPlaceWithAVeryLongDaySaysHowLongItIsToPlay() {
        catalog = new PlaceCatalog(
                List.of(moon(), space()),
                List.of(new SkyBody(
                        "test:giant",
                        "Giant",
                        new Fact.Unknown<>("?"),
                        new Fact.Unknown<>("?"),
                        Optional.empty(),
                        Optional.empty(),
                        Map.of(),
                        new SkyBody.Surface(
                                new Fact.Unknown<>("?"),
                                new Fact.Unknown<>("?"),
                                new Fact.Unknown<>("?"),
                                new Fact.Unknown<>("?"),
                                new Fact.Known<>(116.75, "", Optional.empty(), true)))),
                List.of());
        PlacesScreen screen = page();
        screen.act("reload");
        screen.act("choose:test:giant");

        assertThat(screen.view().details().orElseThrow().facts())
                .contains("Day: 116.75 Earth days (our own rule)", "A day here is very long: about 9 h of play.");

        skyClocks.mainDaySeconds = 1440;
        screen.act("choose:test:giant");
        assertThat(screen.view().details().orElseThrow().facts())
                .contains("A day here is very long: about 4 h of play.");

        settings.realism = Realism.OFF;
        screen.act("choose:test:giant");
        assertThat(screen.view().details().orElseThrow().facts()).noneMatch(fact -> fact.contains("very long"));
    }

    @Test
    void theMoonsLongDayFollowsItsMonthAndShortDaysSayNothing() {
        assertThat(details(page()).facts()).contains("A day here is very long: about 4 h of play.");

        settings.realism = Realism.OFF;
        assertThat(details(page()).facts()).noneMatch(fact -> fact.contains("very long"));

        settings.realism = Realism.BALANCED;
        PlacesScreen screen = page();
        screen.act("choose:" + SPACE);
        assertThat(details(screen).facts()).noneMatch(fact -> fact.contains("very long"));
    }

    @Test
    void thePageOpensOnThePlaceThePlayerIsInAndAClickStays() {
        PlaceSheet space = space();
        PlaceSheet venus = new PlaceSheet(
                "multiversaltale:venus",
                "multiversaltale.places.venus.name",
                space.terrain(),
                space.weather(),
                space.gravity(),
                space.pressure(),
                space.air(),
                space.temperatureMin(),
                space.temperatureMax(),
                space.sunlight(),
                space.dayLength(),
                space.radiation(),
                false,
                List.of());
        catalog = new PlaceCatalog(List.of(moon(), space, venus), List.of(), List.of());
        places("reload");

        ana.head = new Spot(space.worldName(), 0, 0, 0);
        assertThat(chosen(page())).isEqualTo(SPACE);
        ana.head = new Spot(venus.worldName(), 0, 64, 0);
        PlacesScreen screen = page();
        assertThat(chosen(screen)).isEqualTo(venus.id());

        screen.act("choose:" + MOON);
        assertThat(chosen(screen)).isEqualTo(MOON);
    }

    @Test
    void theMainWorldOpensOnTheEarth() {
        catalog = new PlaceCatalog(
                List.of(space(), moon()),
                List.of(body("multiversaltale:sun", null, null), planet("multiversaltale:earth", AU, 365.256)),
                List.of());
        places("reload");
        ana.head = HOME;

        assertThat(chosen(page())).isEqualTo("multiversaltale:earth");
    }

    @Test
    void withNoEarthTheMainWorldOpensOnTheFirstRowShown() {
        catalog = new PlaceCatalog(List.of(space(), moon()), List.of(body("test:AAA", null, null)), List.of());
        places("reload");
        ana.head = HOME;

        PlacesScreen screen = page();
        String first = screen.view().places().getFirst().id();
        assertThat(first).isNotEqualTo(MOON);
        assertThat(chosen(screen)).isEqualTo(first);
    }

    private static String chosen(PlacesScreen page) {
        return page.view().places().stream()
                .filter(PlacesView.Row::chosen)
                .findFirst()
                .orElseThrow()
                .id();
    }

    private static PlaceSheet moon() {
        return moon(new Fact.Unknown<>("no source"));
    }

    private static PlaceSheet moon(Fact<Double> radiation) {
        return new PlaceSheet(
                MOON,
                "multiversaltale.places.moon.name",
                "MT_Moon",
                "weather",
                nasa(1.62),
                nasa(3e-10),
                new Fact.Unknown<>("poorly known"),
                nasa(95),
                nasa(390),
                nasa(1361),
                nasa(29.53),
                radiation,
                false,
                List.of());
    }

    private static PlaceSheet space() {
        return new PlaceSheet(
                SPACE,
                "multiversaltale.places.open_space.name",
                "none",
                "weather",
                new Fact.Unknown<>("nothing falls"),
                new Fact.Known<>(0.0, "almost none", Optional.empty(), true),
                new Fact.Unknown<>("too thin"),
                nasa(116),
                new Fact.Unknown<>("from the sunlight"),
                new Fact.Known<>(1361.0, "", Optional.empty()),
                new Fact.Unknown<>("no day"),
                new Fact.Unknown<>("no source"),
                true,
                List.of());
    }

    private static Fact<Double> nasa(double value) {
        return new Fact.Known<>(
                value,
                "",
                Optional.of(new Fact.Source(
                        "nssdc-moon",
                        "https://nssdc.gsfc.nasa.gov/planetary/factsheet/moonfact.html",
                        LocalDate.of(2026, 12, 24))));
    }

    private final class Hands implements Movers {

        @Override
        public Optional<Spot> feet(PlayerId who) {
            return offline
                    ? Optional.empty()
                    : Optional.of(new Spot(ana.head.world(), ana.head.x(), ana.head.y() - eyes, ana.head.z()));
        }

        @Override
        public CompletableFuture<Optional<Spot>> near(Spot spot) {
            return CompletableFuture.completedFuture(returnWorldGone ? Optional.empty() : Optional.of(spot));
        }

        @Override
        public CompletableFuture<Optional<Spot>> entrance(String world, boolean ground) {
            return CompletableFuture.completedFuture(
                    returnWorldGone && world.equals("vanished")
                            ? Optional.empty()
                            : Optional.of(new Spot(world, 0, 100, 0)));
        }

        @Override
        public CompletableFuture<Optional<Spot>> mainEntrance() {
            return CompletableFuture.completedFuture(Optional.of(HOME));
        }

        @Override
        public void whenPlaced(Rule rule) {
            placement = rule;
        }

        @Override
        public CompletableFuture<Void> move(PlayerId who, Spot to) {
            if (ana.dead) {
                return CompletableFuture.failedFuture(new IllegalStateException("dead"));
            }
            if (moveFails) {
                return CompletableFuture.failedFuture(new IllegalStateException("no"));
            }
            ana.head = to;
            return CompletableFuture.completedFuture(null);
        }
    }

    private final class Store implements ReturnStore {

        @Override
        public Optional<Spot> find(PlayerId who) {
            return Optional.ofNullable(points.get(who));
        }

        @Override
        public boolean save(PlayerId who, Spot point) {
            points.put(who, point);
            return true;
        }

        @Override
        public void erase(PlayerId who) {
            points.remove(who);
        }
    }
}
