package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonStationStoreTest {

    @TempDir
    private Path folder;

    private final PlayerId owner = PlayerId.of(UUID.randomUUID());
    private final PlayerId friend = PlayerId.of(UUID.randomUUID());

    private static final HitNotes NOTES = new HitNotes(new Vec(1, 2, 3), List.of(), "x");

    private JsonStationStore store() {
        return new JsonStationStore(folder, new RecordingLog());
    }

    private Path file() {
        return folder.resolve("stations.json");
    }

    private Station station(String id, int spot) {
        return new Station(
                id, spot, "Home", owner, Set.of(friend), Station.State.OPEN, "claim-" + id, "multiversaltale:moon");
    }

    @Test
    void whatIsSavedIsThereAfterARestart() {
        JsonStationStore first = store();
        assertThat(first.takeSpot(spot -> true)).hasValue(0);
        assertThat(first.save(station("a", 0))).isTrue();
        assertThat(first.save(station("a", 0).named("Away"))).isTrue();

        assertThat(store().all()).containsExactly(station("a", 0).named("Away"));
    }

    @Test
    void aSpotIsNeverHandedOutTwiceAlsoWhenItsStationIsGone() {
        JsonStationStore first = store();
        first.takeSpot(spot -> true);
        first.save(station("a", 0));
        assertThat(first.remove("a")).isTrue();

        assertThat(store().takeSpot(spot -> true)).hasValue(1);
        assertThat(store().all()).isEmpty();
    }

    @Test
    void severalHundredTakenSpotsArePassedOverWithOneWrite() {
        JsonStationStore store = store();

        assertThat(store.takeSpot(spot -> {
                    assertThat(file()).doesNotExist();
                    return spot == 400;
                }))
                .hasValue(400);
        assertThat(store().takeSpot(spot -> true)).hasValue(401);
    }

    @Test
    void aWriteThatFailsLeavesTheNextSpotAsItWas() throws IOException {
        JsonStationStore store = store();
        Path inTheWay = Files.createDirectory(file().resolveSibling("stations.json.tmp"));

        assertThat(store.takeSpot(spot -> spot >= 300)).isEmpty();

        Files.delete(inTheWay);
        assertThat(store.takeSpot(spot -> true)).hasValue(0);
    }

    @Test
    void aFullGridWritesNothingAndUsesUpNoSpot() {
        JsonStationStore store = store();

        assertThat(store.takeSpot(spot -> false)).hasValue(StationStore.FULL);

        assertThat(file()).doesNotExist();
        assertThat(store.takeSpot(spot -> true)).hasValue(0);
    }

    @Test
    void aFileThatCannotBeReadStaysAsItIsAndNothingIsSaved() throws IOException {
        Files.writeString(file(), "{ not json");

        JsonStationStore store = store();

        assertThat(store.readable()).isFalse();
        assertThat(store.takeSpot(spot -> true)).isEmpty();
        assertThat(store.save(station("a", 0))).isFalse();
        assertThat(store.remove("a")).isFalse();
        assertThat(Files.readString(file())).isEqualTo("{ not json");
    }

    @Test
    void aFileOfANewerVersionIsNotWrittenOver() throws IOException {
        String newer = "{\"version\":99,\"nextSpot\":5,\"stations\":[]}";
        Files.writeString(file(), newer);

        assertThat(store().readable()).isFalse();
        assertThat(store().takeSpot(spot -> true)).isEmpty();
        assertThat(Files.readString(file())).isEqualTo(newer);
    }

    @Test
    void aStationFromBeforeTheLinkIsByTheMoon() throws IOException {
        JsonStationStore first = store();
        first.takeSpot(spot -> true);
        first.save(station("a", 0));
        String old = Files.readString(file()).replaceAll(",\\s*\"link\":\\s*\"[^\"]*\"", "");
        assertThat(old).doesNotContain("link");
        Files.writeString(file(), old);

        assertThat(store().all()).containsExactly(station("a", 0));
    }

    /** Two stations of two owners, each with the other as its member, and notes for both; then the file is edited. */
    private String savedThenBroken(UnaryOperator<String> broken) throws IOException {
        JsonStationStore first = store();
        first.takeSpot(spot -> true);
        first.save(station("a", 0));
        first.save(new Station(
                "b", 1, "Far", friend, Set.of(owner), Station.State.OPEN, "claim-b", "multiversaltale:moon"));
        first.remember(owner, "Ana");
        first.remember(friend, "Ben");
        first.note("a", NOTES);
        first.note("b", NOTES);
        String found = broken.apply(Files.readString(file()));
        Files.writeString(file(), found);
        return found;
    }

    private String badName(String saved, PlayerId player) {
        return saved.replaceFirst("(\"" + player.value() + "\":\\s*)\"\\w+\"", "$1{\"odd\": null}");
    }

    @Test
    void aBadNameOfAMemberCostsOnlyThatName() throws IOException {
        PlayerId guest = PlayerId.of(UUID.randomUUID());
        JsonStationStore first = store();
        first.takeSpot(spot -> true);
        Station mine = new Station(
                "a", 0, "Home", owner, Set.of(guest), Station.State.OPEN, "claim-a", "multiversaltale:moon");
        first.save(mine);
        first.remember(owner, "Ana");
        first.remember(guest, "Gus");
        String found = badName(Files.readString(file()), guest);
        Files.writeString(file(), found);
        RecordingLog log = new RecordingLog();

        JsonStationStore second = new JsonStationStore(folder, log);

        assertThat(second.all()).containsExactly(mine);
        assertThat(second.name(owner)).contains("Ana");
        assertThat(second.name(guest)).isEmpty();
        assertThat(log.lines).singleElement().asString().contains("WARN", "Home (a)", ".skipped");
        assertThat(second.save(mine.named("Away"))).isTrue();
        assertThat(folder.resolve("stations.json.skipped")).hasContent(found);
        RecordingLog quiet = new RecordingLog();
        assertThat(new JsonStationStore(folder, quiet).all()).containsExactly(mine.named("Away"));
        assertThat(quiet.lines).isEmpty();
    }

    @Test
    void aStationWhoseOwnersNameIsBadStaysSetAsideWithItsNotes() throws IOException {
        savedThenBroken(saved -> badName(saved, owner));
        RecordingLog log = new RecordingLog();

        JsonStationStore second = new JsonStationStore(folder, log);

        assertThat(second.all()).extracting(Station::id).containsExactly("b");
        assertThat(log.contains("Home (a)")).isTrue();
        assertThat(folder.resolve("stations.json.skipped")).doesNotExist();
        assertThat(second.takeSpot(spot -> true)).hasValue(2);

        JsonStationStore third = store();
        assertThat(third.all()).extracting(Station::id).containsExactly("b");
        assertThat(third.hitNotes("a")).contains(NOTES);
        assertThat(Files.readString(file())).contains("\"odd\": null", "claim-a");
    }

    @Test
    void aBadHitNoteIsDroppedOnlyAfterACopy() throws IOException {
        String found = savedThenBroken(saved -> saved.replaceFirst("\"passed\":\\s*\"x\"", "\"passed\": {}"));
        RecordingLog log = new RecordingLog();

        JsonStationStore second = new JsonStationStore(folder, log);

        assertThat(second.hitNotes("a")).isEmpty();
        assertThat(second.hitNotes("b")).contains(NOTES);
        assertThat(log.lines).singleElement().asString().contains("WARN", "hit notes", "Home (a)");
        assertThat(second.save(station("a", 0).named("Away"))).isTrue();
        assertThat(folder.resolve("stations.json.skipped")).hasContent(found);
        JsonStationStore third = store();
        assertThat(third.hitNotes("b")).contains(NOTES);
        assertThat(third.all()).hasSize(2);
    }

    @Test
    void withoutACopyNothingIsWrittenOverTheFile() throws IOException {
        String found = savedThenBroken(saved -> saved.replaceFirst("\"passed\":\\s*\"x\"", "\"passed\": {}"));
        Files.createDirectory(folder.resolve("stations.json.skipped"));

        JsonStationStore second = store();

        assertThat(second.readable()).isFalse();
        assertThat(second.save(station("c", 5))).isFalse();
        assertThat(Files.readString(file())).isEqualTo(found);
    }

    @Test
    void oneDamagedRecordIsKeptAndTheOthersWork() throws IOException {
        JsonStationStore first = store();
        first.takeSpot(spot -> true);
        first.save(station("a", 0));
        Files.writeString(
                file(), Files.readString(file()).replaceFirst("\"stations\":\\s*\\[", "\"stations\":[{\"id\":\"x\"},"));

        JsonStationStore second = store();
        assertThat(second.all()).containsExactly(station("a", 0));
        assertThat(second.save(station("b", 1))).isTrue();

        assertThat(Files.readString(file())).contains("\"x\"");
        assertThat(store().all()).containsExactlyInAnyOrder(station("a", 0), station("b", 1));
    }
}
