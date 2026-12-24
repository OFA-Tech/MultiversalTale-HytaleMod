package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class SkyListTest {

    private final RecordingLog log = new RecordingLog();
    private final FakeTable table = new FakeTable();
    private final SkyList<Entry> list = new SkyList<>(Entry::id, log);

    @Test
    void entriesAddedBeforeTheStartAreThereAfterIt() {
        list.add("moons", 0, new Entry("moons:blood", "red"));

        list.start(table);

        assertThat(list.all()).containsExactly(new Entry("moons:blood", "red"));
    }

    @Test
    void entriesAddedAfterTheStartAreThereAtOnce() {
        list.start(table);

        list.add("moons", 0, new Entry("moons:blood", "red"));

        assertThat(list.find("moons:blood")).contains(new Entry("moons:blood", "red"));
        assertThat(list.find("moons:blue")).isEmpty();
    }

    @Test
    void anEntryTakenOutBeforeTheStartNeverComes() {
        list.add("moons", 0, new Entry("moons:blood", "red")).close();

        list.start(table);

        assertThat(list.all()).isEmpty();
    }

    @Test
    void anEntryAddedBeforeTheStartCanBeTakenOutAfterIt() {
        Subscription added = list.add("moons", 0, new Entry("moons:blood", "red"));
        list.start(table);

        added.close();

        assertThat(list.all()).isEmpty();
    }

    @Test
    void theModAndItsPriorityReachTheTable() {
        list.add("first", 5, new Entry("moons:blood", "red"));
        list.start(table);
        list.add("second", 1, new Entry("moons:blood", "blue"));

        assertThat(list.find("moons:blood")).contains(new Entry("moons:blood", "red"));
        assertThat(table.mods()).containsExactlyInAnyOrder("first", "second");
    }

    @Test
    void entriesComeSortedById() {
        list.start(table);
        list.add("moons", 0, new Entry("z:last", ""));
        list.change(List.of(set("a.json", "a:first", "new")));

        assertThat(list.all()).extracting(Entry::id).containsExactly("a:first", "z:last");
    }

    @Test
    void anAdminsFileWinsOverEveryPriority() {
        list.start(table);
        list.add("moons", Integer.MAX_VALUE, new Entry("moons:blood", "red"));

        list.change(List.of(set("moon.json", "moons:blood", "green")));

        assertThat(list.all()).containsExactly(new Entry("moons:blood", "green"));
    }

    @Test
    void aFileWaitsForAnAddonThatStartsLater() {
        list.start(table);
        list.change(List.of(append("moon.json", "moons:blood", "+file")));

        list.add("moons", 0, new Entry("moons:blood", "red"));

        assertThat(list.all()).containsExactly(new Entry("moons:blood", "red+file"));
    }

    @Test
    void twoFilesForOneIdAreBothAppliedInTheirOrder() {
        list.start(table);
        list.add("moons", 0, new Entry("moons:blood", "red"));

        list.change(List.of(append("a.json", "moons:blood", "+a"), append("b.json", "moons:blood", "+b")));

        assertThat(list.all()).containsExactly(new Entry("moons:blood", "red+a+b"));
    }

    @Test
    void aFileThatDoesNotFitIsReportedOnceAndTheEntryOfTheModStays() {
        list.start(table);
        list.add("moons", 0, new Entry("moons:blood", "red"));
        list.change(List.of(broken("moon.json", "moons:blood"), set("b.json", "test:other", "new")));

        list.all();

        assertThat(list.all()).containsExactly(new Entry("moons:blood", "red"), new Entry("test:other", "new"));
        assertThat(log.lines).hasSize(1).first().asString().contains("moon.json", "does not fit");
    }

    @Test
    void readingTheFilesAgainForgetsTheOldChangesAndReportsAnew() {
        list.start(table);
        list.change(List.of(broken("moon.json", "moons:blood"), set("b.json", "test:other", "new")));
        list.all();

        list.change(List.of(broken("moon.json", "moons:blood")));

        assertThat(list.all()).isEmpty();
        assertThat(log.lines).hasSize(2);
    }

    @Test
    void afterTheStopNothingIsLeftInTheTable() {
        list.start(table);
        list.add("moons", 0, new Entry("moons:blood", "red"));
        list.change(List.of(set("b.json", "test:other", "new")));

        list.stop();

        assertThat(table.all()).isEmpty();
        assertThat(list.all()).isEmpty();
    }

    @Test
    void closingTwiceOrAfterTheStopDoesNothing() {
        list.start(table);
        Subscription added = list.add("moons", 0, new Entry("moons:blood", "red"));
        list.stop();

        added.close();
        added.close();

        assertThat(table.closed).isEqualTo(1);
    }

    @Test
    void anEntryNeedsAMod() {
        assertThatIllegalArgumentException().isThrownBy(() -> list.add(" ", 0, new Entry("moons:blood", "red")));
    }

    private static EntryChange<Entry> set(String file, String id, String value) {
        return new EntryChange<>(file, id, before -> new Entry(id, value));
    }

    private static EntryChange<Entry> append(String file, String id, String more) {
        return new EntryChange<>(
                file, id, before -> new Entry(id, before.map(Entry::value).orElse("") + more));
    }

    private static EntryChange<Entry> broken(String file, String id) {
        return new EntryChange<>(file, id, before -> {
            throw new IllegalArgumentException("does not fit");
        });
    }

    private record Entry(String id, String value) {}

    /** Works like ControlCore's table: the higher priority wins. */
    private static final class FakeTable implements EntryTable<Entry> {

        private record Put(String modId, int priority, Entry entry) {}

        private final List<Put> puts = new ArrayList<>();
        private int closed;

        @Override
        public Subscription put(String modId, int priority, Entry entry) {
            Put put = new Put(modId, priority, entry);
            puts.add(put);
            return () -> {
                closed++;
                puts.remove(put);
            };
        }

        @Override
        public Collection<Entry> all() {
            Map<String, Entry> winners = new TreeMap<>();
            puts.stream()
                    .sorted(Comparator.comparingInt(Put::priority))
                    .forEach(put -> winners.put(put.entry().id(), put.entry()));
            return winners.values();
        }

        List<String> mods() {
            return puts.stream().map(Put::modId).toList();
        }
    }
}
