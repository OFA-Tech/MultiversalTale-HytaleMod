package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.Purse;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.domain.result.Result;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StationsTest {

    private static final PlaceSheet SPACE = space();

    private final PlayerId ana = PlayerId.of(UUID.randomUUID());
    private final PlayerId bo = PlayerId.of(UUID.randomUUID());
    private final PlayerId cy = PlayerId.of(UUID.randomUUID());
    private final PlayerId admin = PlayerId.of(UUID.randomUUID());

    private final Store store = new Store();
    private final Claims claims = new Claims();
    private final Deck deck = new Deck();
    private final Wallet wallet = new Wallet();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private boolean allowed = true;
    private boolean fighting;
    private boolean opens = true;
    private Stations stations;

    @BeforeEach
    void start() {
        Places places = Places.withoutOwners(() -> new PlaceCatalog(List.of(SPACE), List.of()));
        PlaceWorlds worlds = new PlaceWorlds(
                places,
                sheet -> opens
                        ? CompletableFuture.completedFuture(null)
                        : CompletableFuture.failedFuture(new IllegalStateException("no")),
                new RecordingLog(),
                new FakeClock());
        stations = new Stations(
                store,
                claims,
                deck,
                wallet,
                places,
                worlds,
                (player, permission) -> permission.endsWith(".admin") ? player.equals(admin) : allowed,
                new RecordingLog(),
                new DomainEventBus(new RecordingLog()));
        stations.use(player -> fighting, settings);
        wallet.iron.put(ana, 40);
        wallet.copper.put(ana, 20);
    }

    private Result<Station> create(PlayerId who, String name) {
        return stations.create(who, name).join();
    }

    private Station made() {
        return create(ana, "Home").value();
    }

    private String refusal(Result<?> result) {
        assertThat(result.isFailure()).isTrue();
        return result.error().code();
    }

    private void nothingHappened() {
        assertThat(store.all()).isEmpty();
        assertThat(claims.made).isEmpty();
        assertThat(deck.placed).isEmpty();
        assertThat(wallet.iron).containsEntry(ana, 40);
        assertThat(wallet.copper).containsEntry(ana, 20);
    }

    @Test
    void aStationIsSavedClaimedBuiltAndPaid() {
        Station station = made();

        assertThat(store.all()).containsExactly(station);
        assertThat(station.state()).isEqualTo(Station.State.OPEN);
        assertThat(claims.made).containsOnlyKeys(station.claim());
        assertThat(claims.kept.get(station.claim())).isEqualTo(station);
        assertThat(deck.placed).containsExactly(Stations.middle(SPACE.worldName(), 0));
        assertThat(wallet.iron).containsEntry(ana, 0);
        assertThat(wallet.copper).containsEntry(ana, 0);
    }

    @Test
    void oneBarTooFewTakesAndMakesNothing() {
        wallet.copper.put(ana, 19);

        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Price");

        assertThat(store.all()).isEmpty();
        assertThat(claims.made).isEmpty();
        assertThat(wallet.iron).containsEntry(ana, 40);
    }

    @Test
    void whatIsCheckedFirstRefuses() {
        allowed = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.NotAllowed");
        allowed = true;
        fighting = true;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.InFight");
        fighting = false;
        claims.working = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Claims");
        claims.working = true;
        store.readable = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Unreadable");
        store.readable = true;
        assertThat(refusal(create(ana, "  "))).isEqualTo("Station.BadName");
        assertThat(refusal(create(ana, "a".repeat(33)))).isEqualTo("Station.BadName");
        assertThat(refusal(create(ana, "a\nb"))).isEqualTo("Station.BadName");
        nothingHappened();
    }

    @Test
    void aFailureAtEachStepUndoesTheEarlierOnesAndTakesNothing() {
        opens = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Unavailable");
        opens = true;
        start();
        claims.refuses = true;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Failed");
        nothingHappened();
        claims.refuses = false;
        deck.places = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Failed");
        nothingHappened();
        deck.places = true;
        wallet.takes = false;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Price");
        nothingHappened();
        wallet.takes = true;
        store.savesLeft = 0;
        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.NotSaved");
        nothingHappened();
    }

    @Test
    void oneStationEachUntilItIsClosed() {
        Station first = made();
        wallet.iron.put(ana, 40);
        wallet.copper.put(ana, 20);

        assertThat(refusal(create(ana, "Two"))).isEqualTo("Station.Limit");
        assertThat(stations.close(ana, first.id()).isSuccess()).isTrue();
        Station second = create(ana, "Two").value();

        assertThat(second.spot()).isEqualTo(1);
    }

    @Test
    void aSecondPressWhileTheFirstIsStillBeingMadeIsRefused() {
        wallet.later = new CompletableFuture<>();
        stations.create(ana, "Home");

        assertThat(refusal(create(ana, "Home"))).isEqualTo("Station.Busy");
    }

    @Test
    void closingKeepsTheClaimForUsingAndTouchesNoBlock() {
        Station station = made();
        stations.invite(ana, station.id(), bo);

        assertThat(stations.close(ana, station.id()).isSuccess()).isTrue();

        Station closed = store.all().getFirst();
        assertThat(closed.state()).isEqualTo(Station.State.CLOSED);
        assertThat(claims.kept.get(station.claim())).isEqualTo(closed);
        assertThat(claims.made).containsKey(station.claim());
        assertThat(deck.removed).isEmpty();
        assertThat(refusal(stations.rename(ana, station.id(), "New"))).isEqualTo("Station.Unknown");
    }

    @Test
    void onlyTheOwnerOrAnAdminChangesAStationAndAMemberMayOnlyLeave() {
        Station station = made();
        String id = station.id();
        stations.invite(ana, id, bo);

        for (PlayerId other : List.of(bo, cy)) {
            assertThat(refusal(stations.rename(other, id, "Mine"))).isEqualTo("Station.NotYours");
            assertThat(refusal(stations.invite(other, id, cy))).isEqualTo("Station.NotYours");
            assertThat(refusal(stations.handOver(other, id, bo))).isEqualTo("Station.NotYours");
            assertThat(refusal(stations.close(other, id))).isEqualTo("Station.NotYours");
        }
        assertThat(refusal(stations.remove(cy, id, bo))).isEqualTo("Station.NotYours");
        assertThat(stations.remove(bo, id, bo).isSuccess()).isTrue();
        assertThat(stations.rename(admin, id, "Fine").isSuccess()).isTrue();
        assertThat(claims.kept.get(station.claim()).name()).isEqualTo("Fine");
        assertThat(claims.kept.get(station.claim()).members()).isEmpty();
    }

    @Test
    void atMostEightMembers() {
        String id = made().id();
        assertThat(Station.MOST_MEMBERS).isEqualTo(8);
        for (int n = 0; n < Station.MOST_MEMBERS; n++) {
            assertThat(stations.invite(ana, id, PlayerId.of(UUID.randomUUID())).isSuccess())
                    .isTrue();
        }

        assertThat(refusal(stations.invite(ana, id, cy))).isEqualTo("Station.Full");
        assertThat(refusal(stations.invite(ana, id, ana))).isEqualTo("Station.Already");
    }

    @Test
    void aStationGoesOnlyToAMemberWhoHasRoomForIt() {
        String id = made().id();
        assertThat(refusal(stations.handOver(ana, id, bo))).isEqualTo("Station.NotMember");
        stations.invite(ana, id, bo);
        wallet.iron.put(bo, 40);
        wallet.copper.put(bo, 20);
        Station theirs = create(bo, "Theirs").value();

        assertThat(refusal(stations.handOver(ana, id, bo))).isEqualTo("Station.Limit");
        stations.close(bo, theirs.id());
        assertThat(stations.handOver(ana, id, bo).isSuccess()).isTrue();

        assertThat(stations.owned(bo)).map(Station::id).containsExactly(id);
        assertThat(stations.owned(ana)).isEmpty();
    }

    @Test
    void aStationACrashLeftHalfMadeIsRemovedWithItsClaimAndTheOthersAreClaimedRight() {
        Station good = made();
        Station half = new Station("half", 1, "Half", bo, java.util.Set.of(), Station.State.MAKING, "");
        store.save(half);
        Spot middle = Stations.middle(SPACE.worldName(), 1);
        claims.made.put("orphan", "Half@" + middle.x());
        claims.kept.clear();

        stations.recover();

        assertThat(store.all()).containsExactly(good);
        assertThat(claims.made).containsOnlyKeys(good.claim());
        assertThat(claims.kept).containsOnlyKeys(good.claim());
    }

    private static PlaceSheet space() {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "multiversaltale:open_space",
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

    private static final class Store implements StationStore {
        private final Map<String, Station> stations = new LinkedHashMap<>();
        private boolean readable = true;
        private int savesLeft = Integer.MAX_VALUE;
        private int spot;

        @Override
        public boolean readable() {
            return readable;
        }

        @Override
        public List<Station> all() {
            return List.copyOf(stations.values());
        }

        @Override
        public OptionalInt takeSpot() {
            return OptionalInt.of(spot++);
        }

        @Override
        public boolean save(Station station) {
            if (savesLeft == 0) {
                return false;
            }
            savesLeft--;
            stations.put(station.id(), station);
            return true;
        }

        @Override
        public boolean remove(String id) {
            stations.remove(id);
            return true;
        }
    }

    private static final class Claims implements StationClaims {
        private final Map<String, String> made = new HashMap<>();
        private final Map<String, Station> kept = new HashMap<>();
        private boolean working = true;
        private boolean refuses;

        @Override
        public boolean working() {
            return working;
        }

        @Override
        public Optional<String> create(String name, String world, int x, int z) {
            if (refuses) {
                return Optional.empty();
            }
            String id = UUID.randomUUID().toString();
            made.put(id, name + "@" + (double) x);
            return Optional.of(id);
        }

        @Override
        public Optional<String> find(String name, String world, int x, int z) {
            return made.entrySet().stream()
                    .filter(claim -> claim.getValue().equals(name + "@" + (double) x))
                    .map(Map.Entry::getKey)
                    .findFirst();
        }

        @Override
        public boolean keep(Station station) {
            kept.put(station.claim(), station);
            return true;
        }

        @Override
        public boolean release(String claimId) {
            made.remove(claimId);
            return true;
        }
    }

    private static final class Deck implements StationDeck {
        private final List<Spot> placed = new ArrayList<>();
        private final List<Spot> removed = new ArrayList<>();
        private boolean places = true;

        @Override
        public CompletableFuture<Boolean> place(Spot middle) {
            if (places) {
                placed.add(middle);
            }
            return CompletableFuture.completedFuture(places);
        }

        @Override
        public CompletableFuture<Void> remove(Spot middle) {
            placed.remove(middle);
            removed.add(middle);
            return CompletableFuture.completedFuture(null);
        }
    }

    private static final class Wallet implements Purse {
        private final Map<PlayerId, Integer> iron = new HashMap<>();
        private final Map<PlayerId, Integer> copper = new HashMap<>();
        private boolean takes = true;
        private CompletableFuture<Boolean> later;

        @Override
        public CompletableFuture<Boolean> has(PlayerId player, int ironBars, int copperBars) {
            return CompletableFuture.completedFuture(carries(player, ironBars, copperBars));
        }

        private boolean carries(PlayerId player, int ironBars, int copperBars) {
            return iron.getOrDefault(player, 0) >= ironBars && copper.getOrDefault(player, 0) >= copperBars;
        }

        @Override
        public CompletableFuture<Boolean> take(PlayerId player, int ironBars, int copperBars) {
            if (later != null) {
                return later;
            }
            if (!takes || !carries(player, ironBars, copperBars)) {
                return CompletableFuture.completedFuture(false);
            }
            iron.merge(player, -ironBars, Integer::sum);
            copper.merge(player, -copperBars, Integer::sum);
            return CompletableFuture.completedFuture(true);
        }
    }
}
