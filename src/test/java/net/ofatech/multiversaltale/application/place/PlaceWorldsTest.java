package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import org.junit.jupiter.api.Test;

class PlaceWorldsTest {

    private static final PlaceSheet MOON = place("test:moon");
    private static final PlaceSheet MARS = place("test:green");

    private final List<String> asked = new ArrayList<>();
    private CompletableFuture<Void> answer = new CompletableFuture<>();
    private final PlaceWorlds worlds = new PlaceWorlds(
            TestPlaces.all(),
            place -> {
                asked.add(place.id());
                return answer;
            },
            new RecordingLog());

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
                new RecordingLog());

        assertThat(broken.open(MOON)).isCompletedWithValue(false);
        assertThat(broken.whyUnavailable(MOON)).contains("already exists");
    }

    @Test
    void theNextTravellerTriesAgain() {
        answer = CompletableFuture.failedFuture(new IllegalStateException("disk full"));
        worlds.open(MOON);

        answer = CompletableFuture.completedFuture(null);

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
                new RecordingLog());

        assertThat(taken.open(MOON)).isCompletedWithValue(false);
        assertThat(asked).isEmpty();
        assertThat(taken.whyUnavailable(MOON))
                .hasValueSatisfying(why -> assertThat(why).contains("test_moon"));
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
