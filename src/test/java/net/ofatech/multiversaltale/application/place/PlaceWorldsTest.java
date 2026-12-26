package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.ports.place.WorldOpener;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.Test;

class PlaceWorldsTest {

    private static final PlaceSheet MOON = place("test:moon");
    private static final PlaceSheet MARS = place("test:green");

    private final List<String> asked = new ArrayList<>();
    private CompletableFuture<Void> answer = new CompletableFuture<>();
    private final FakeClock clock = new FakeClock();
    private final RecordingLog log = new RecordingLog();
    private final Places places = TestPlaces.all();
    private final PlaceWorlds worlds = new PlaceWorlds(
            places,
            place -> {
                asked.add(place.id());
                return answer;
            },
            log,
            clock);

    @Test
    void aPlaceThatNamesAMissingFileIsAProblemForAdminsAndIsWarnedOnceButStaysOn() {
        Places some = TestPlaces.all();
        new PlaceWorlds(
                some,
                new WorldOpener() {
                    @Override
                    public CompletableFuture<Void> open(PlaceSheet place) {
                        return answer;
                    }

                    @Override
                    public List<String> missingFiles(PlaceSheet place) {
                        return place.id().equals("test:moon") ? List.of("test:moon names no such file") : List.of();
                    }
                },
                log,
                clock);
        // Before every mod has started, the game may not have read the files yet.
        some.reload();
        assertThat(some.problems()).isEmpty();

        some.allModsStarted();
        some.reload();

        assertThat(some.problems())
                .containsExactly(new PlaceCatalog.Problem("test.moon.json", "test:moon names no such file"));
        assertThat(some.get("test:moon")).isPresent();
        assertThat(log.lines).containsOnlyOnce("WARN test:moon names no such file");
    }

    @Test
    void aCheckForFilesThatFailsStopsNothing() {
        Places some = TestPlaces.all();
        new PlaceWorlds(
                some,
                new WorldOpener() {
                    @Override
                    public CompletableFuture<Void> open(PlaceSheet place) {
                        return answer;
                    }

                    @Override
                    public List<String> missingFiles(PlaceSheet place) {
                        throw new IllegalStateException("not there");
                    }
                },
                log,
                clock);

        some.allModsStarted();

        assertThat(some.problems()).isEmpty();
        assertThat(some.get("test:moon")).isPresent();
    }

    @Test
    void nothingIsOpenedBeforeSomeoneNeedsIt() {
        assertThat(asked).isEmpty();
        assertThat(worlds.whyUnavailable(MOON)).isEmpty();
    }

    @Test
    void twoPlayersAtTheSameMomentShareOneOpening() {
        CompletableFuture<Boolean> first = worlds.open(MOON);
        CompletableFuture<Boolean> second = worlds.open(MOON);
        answer.complete(null);

        assertThat(asked).containsExactly("test:moon");
        assertThat(first).isCompletedWithValue(true);
        assertThat(second).isCompletedWithValue(true);
    }

    @Test
    void aFailureSaysWhyAndLeavesOtherPlacesAlone() {
        answer = CompletableFuture.failedFuture(new CompletionException(new IllegalStateException("no such terrain")));
        assertThat(worlds.open(MOON)).isCompletedWithValue(false);

        answer = CompletableFuture.completedFuture(null);
        assertThat(worlds.open(MARS)).isCompletedWithValue(true);

        assertThat(worlds.whyUnavailable(MOON)).contains("no such terrain");
        assertThat(worlds.whyUnavailable(MARS)).isEmpty();
    }

    @Test
    void anErrorThrownAtOnceIsAFailureToo() {
        PlaceWorlds broken = new PlaceWorlds(
                TestPlaces.all(),
                place -> {
                    throw new IllegalArgumentException("already exists");
                },
                new RecordingLog(),
                clock);

        assertThat(broken.open(MOON)).isCompletedWithValue(false);
        assertThat(broken.whyUnavailable(MOON)).contains("already exists");
    }

    @Test
    void theNextTravellerTriesAgain() {
        answer = CompletableFuture.failedFuture(new IllegalStateException("disk full"));
        worlds.open(MOON);

        answer = CompletableFuture.completedFuture(null);

        clock.now = clock.now.plusSeconds(10);

        assertThat(worlds.open(MOON)).isCompletedWithValue(true);
        assertThat(worlds.whyUnavailable(MOON)).isEmpty();
        assertThat(asked).hasSize(2);
    }

    @Test
    void aWorldOfAnotherPlaceIsNotOpened() {
        WorldOwners other = new WorldOwners() {
            @Override
            public Saved read(String world) {
                return new Saved(Optional.of(new Owner("other", "other:place")), true);
            }

            @Override
            public void claim(String world, Owner owner) {}

            @Override
            public void disputed(Set<String> worlds) {}
        };
        PlaceWorlds taken = new PlaceWorlds(
                new Places(() -> new PlaceCatalog(List.of(MOON), List.of()), other),
                place -> {
                    asked.add(place.id());
                    return answer;
                },
                new RecordingLog(),
                clock);

        assertThat(taken.open(MOON)).isCompletedWithValue(false);
        assertThat(asked).isEmpty();
        assertThat(taken.whyUnavailable(MOON))
                .hasValueSatisfying(why -> assertThat(why).contains("test_moon"));
    }

    @Test
    void aFailureIsAnsweredFromMemoryForTenSecondsAndLoggedOnce() {
        answer = CompletableFuture.failedFuture(new IllegalStateException("disk full"));

        for (int i = 0; i < 20; i++) {
            assertThat(worlds.open(MOON)).isCompletedWithValue(false);
            clock.now = clock.now.plusMillis(250);
        }
        assertThat(asked).hasSize(1);
        assertThat(log.lines).hasSize(1);
        assertThat(worlds.whyUnavailable(MOON)).contains("disk full");

        clock.now = clock.now.plusSeconds(5);
        worlds.open(MOON);
        assertThat(asked).hasSize(2);
        assertThat(log.lines).hasSize(2);
    }

    @Test
    void anOpeningThatTakesLongToFailIsRememberedFromThenOn() {
        CompletableFuture<Void> slow = new CompletableFuture<>();
        answer = slow;
        worlds.open(MOON);
        clock.now = clock.now.plusSeconds(25);
        slow.completeExceptionally(new IllegalStateException("disk full"));

        worlds.open(MOON);

        assertThat(asked).hasSize(1);
    }

    @Test
    void aReloadWhileAWorldIsOpeningForgetsItsFailure() {
        CompletableFuture<Void> slow = new CompletableFuture<>();
        answer = slow;
        worlds.open(MOON);
        places.reload();
        slow.completeExceptionally(new IllegalStateException("disk full"));

        worlds.open(MOON);

        assertThat(asked).hasSize(2);
    }

    @Test
    void aReloadForgetsTheFailure() {
        answer = CompletableFuture.failedFuture(new IllegalStateException("disk full"));
        worlds.open(MOON);
        answer = CompletableFuture.completedFuture(null);

        places.reload();

        assertThat(worlds.open(MOON)).isCompletedWithValue(true);
    }

    @Test
    void askingWhetherItIsOpeningNeverWaitsForAnOpening() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        PlaceWorlds slow = new PlaceWorlds(
                TestPlaces.all(),
                place -> {
                    inside.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        throw new IllegalStateException(e);
                    }
                    return answer;
                },
                log,
                clock);
        Thread opening = new Thread(() -> slow.open(MOON));
        opening.start();
        inside.await();
        try {
            assertThat(CompletableFuture.supplyAsync(() -> slow.isOpening(MOON)).get(5, TimeUnit.SECONDS))
                    .isTrue();
        } finally {
            release.countDown();
            opening.join();
        }
    }

    private static PlaceSheet place(String id) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                id,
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
                false,
                List.of());
    }
}
