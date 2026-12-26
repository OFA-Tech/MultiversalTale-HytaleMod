package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonStationStoreTest {

    @TempDir
    private Path folder;

    private final PlayerId owner = PlayerId.of(UUID.randomUUID());
    private final PlayerId friend = PlayerId.of(UUID.randomUUID());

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
        assertThat(first.takeSpot()).hasValue(0);
        assertThat(first.save(station("a", 0))).isTrue();
        assertThat(first.save(station("a", 0).named("Away"))).isTrue();

        assertThat(store().all()).containsExactly(station("a", 0).named("Away"));
    }

    @Test
    void aSpotIsNeverHandedOutTwiceAlsoWhenItsStationIsGone() {
        JsonStationStore first = store();
        first.takeSpot();
        first.save(station("a", 0));
        assertThat(first.remove("a")).isTrue();

        assertThat(store().takeSpot()).hasValue(1);
        assertThat(store().all()).isEmpty();
    }

    @Test
    void aFileThatCannotBeReadStaysAsItIsAndNothingIsSaved() throws IOException {
        Files.writeString(file(), "{ not json");

        JsonStationStore store = store();

        assertThat(store.readable()).isFalse();
        assertThat(store.takeSpot()).isEmpty();
        assertThat(store.save(station("a", 0))).isFalse();
        assertThat(store.remove("a")).isFalse();
        assertThat(Files.readString(file())).isEqualTo("{ not json");
    }

    @Test
    void aFileOfANewerVersionIsNotWrittenOver() throws IOException {
        String newer = "{\"version\":99,\"nextSpot\":5,\"stations\":[]}";
        Files.writeString(file(), newer);

        assertThat(store().readable()).isFalse();
        assertThat(store().takeSpot()).isEmpty();
        assertThat(Files.readString(file())).isEqualTo(newer);
    }

    @Test
    void aStationFromBeforeTheLinkIsByTheMoon() throws IOException {
        JsonStationStore first = store();
        first.takeSpot();
        first.save(station("a", 0));
        String old = Files.readString(file()).replaceAll(",\\s*\"link\":\\s*\"[^\"]*\"", "");
        assertThat(old).doesNotContain("link");
        Files.writeString(file(), old);

        assertThat(store().all()).containsExactly(station("a", 0));
    }

    @Test
    void oneDamagedRecordIsKeptAndTheOthersWork() throws IOException {
        JsonStationStore first = store();
        first.takeSpot();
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
