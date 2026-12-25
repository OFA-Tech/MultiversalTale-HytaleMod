package net.ofatech.multiversaltale.application.sky;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.sky.EntryChange;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class SkyListTest {

    private final RecordingLog log = new RecordingLog();
    private final FakeTable table = new FakeTable();
    private final FakeClock clock = new FakeClock();
    private final SkyList<Entry> list = new SkyList<>(Entry::id, log, clock);

    @Test
    void aChangeThatSwitchesAnEntryOffTakesItOut() {
        list.start(table);
        list.serverStarted();
        list.add("moons", 0, new Entry("moons:blood", "red"));

        list.change(List.of(off("moon.json", "moons:blood")));

        assertThat(list.all()).isEmpty();
        assertThat(list.judge()).isEmpty();
    }

    @Test
    void switchingOffWhatIsNotThereIsReported() {
        list.start(table);
        list.serverStarted();
        list.change(List.of(off("moon.json", "moons:blod")));

        assertThat(list.judge()).extracting(PlaceCatalog.Problem::file).containsExactly("moon.json");
    }

    @Test
    void readingTheListBeforeItIsJudgedReportsNothing() {
        list.start(table);
        list.change(List.of(broken("moon.json", "moons:blood")));

        list.all();

        assertThat(log.lines).isEmpty();
    }

    @Test
    void theFilesAreJudgedAgainWhenTheEntriesChangeAndReportedOnce() {
        list.start(table);
        list.serverStarted();
        list.change(List.of(broken("moon.json", "moons:blood")));
        assertThat(list.judge()).hasSize(1);
        assertThat(list.judge()).hasSize(1);
        assertThat(log.lines).hasSize(1);

        list.change(List.of(needsAnEntry("sun.json", "moons:sun")));
        list.judge();
        Subscription added = list.add("moons", 0, new Entry("moons:sun", "red"));
        assertThat(log.lines).hasSize(2);

        added.close();

        assertThat(log.lines).hasSize(3).last().asString().contains("sun.json");
    }

    private static EntryChange<Entry> off(String file, String id) {
        return new EntryChange<>(file, id, before -> null);
    }

    private static EntryChange<Entry> needsAnEntry(String file, String id) {
        return new EntryChange<>(file, id, before -> before.orElseThrow(() -> new IllegalArgumentException("alone")));
    }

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
        list.serverStarted();
        list.add("moons", 0, new Entry("moons:blood", "red"));
        list.change(List.of(broken("moon.json", "moons:blood"), set("b.json", "test:other", "new")));

        list.judge();
        list.judge();

        assertThat(list.all()).containsExactly(new Entry("moons:blood", "red"), new Entry("test:other", "new"));
        assertThat(log.lines).hasSize(1).first().asString().contains("moon.json", "does not fit");
    }

    @Test
    void readingTheFilesAgainForgetsTheOldChangesAndReportsAnew() {
        list.start(table);
        list.serverStarted();
        list.change(List.of(broken("moon.json", "moons:blood"), set("b.json", "test:other", "new")));
        list.judge();

        list.change(List.of(broken("moon.json", "moons:blood")));
        list.judge();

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

    @Test
    void aChangeMadeInTheTableByOthersShowsWithinTenSeconds() {
        list.start(table);
        list.add("moons", 0, new Entry("moons:blood", "red"));
        list.all();

        table.put("panel", 1, new Entry("moons:blood", "blue"));
        clock.now = clock.now.plusSeconds(9);
        assertThat(list.all()).containsExactly(new Entry("moons:blood", "red"));

        clock.now = clock.now.plusSeconds(1);
        assertThat(list.all()).containsExactly(new Entry("moons:blood", "blue"));
    }

    @Test
    void ourOwnChangesShowAtOnce() {
        list.start(table);
        Subscription added = list.add("moons", 0, new Entry("moons:blood", "red"));
        assertThat(list.all()).hasSize(1);
        list.change(List.of(set("b.json", "test:other", "new")));
        assertThat(list.all()).hasSize(2);
        added.close();
        assertThat(list.all()).hasSize(1);
        list.add("moons", 0, new Entry("moons:blue", "blue"));
        assertThat(list.all()).hasSize(2);
        list.stop();
        assertThat(list.all()).isEmpty();
    }

    @Test
    void nothingIsJudgedWhileModsAreStillStarting() {
        list.start(table);
        list.change(List.of(off("moon.json", "moons:blood")));
        list.add("other", 0, new Entry("other:one", ""));
        assertThat(list.judge()).isEmpty();

        list.add("moons", 0, new Entry("moons:blood", "red"));
        list.serverStarted();

        assertThat(log.lines).isEmpty();
    }

    @Test
    void whatIsStillWrongWhenTheServerHasStartedIsLoggedThen() {
        list.start(table);
        list.change(List.of(off("moon.json", "moons:blood")));

        list.serverStarted();

        assertThat(log.lines).singleElement().asString().contains("moon.json");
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

    @Test
    void anEntryIsTakenOutOfATableOnlyOnce() {
        List<String> closed = new ArrayList<>();
        EntryTable<Entry> counting = new EntryTable<>() {
            @Override
            public Subscription put(String modId, int priority, Entry entry) {
                return () -> closed.add(entry.id());
            }

            @Override
            public Collection<Entry> all() {
                return List.of();
            }
        };
        list.add("moons", 0, new Entry("moons:blood", "red"));
        list.start(counting);

        list.leave();
        list.leave();
        list.stop();

        assertThat(closed).containsExactly("moons:blood");
    }

    @Test
    void aStartThatThrowsHalfWayCanBeLeftAndDoneAgain() {
        List<String> in = new ArrayList<>();
        EntryTable<Entry> failing = new EntryTable<>() {
            @Override
            public Subscription put(String modId, int priority, Entry entry) {
                if (!in.isEmpty()) {
                    throw new IllegalStateException("full");
                }
                in.add(entry.id());
                return () -> in.remove(entry.id());
            }

            @Override
            public Collection<Entry> all() {
                return List.of();
            }
        };
        list.add("moons", 0, new Entry("moons:a", "red"));
        list.add("moons", 0, new Entry("moons:b", "red"));
        assertThatThrownBy(() -> list.start(failing)).hasMessage("full");

        list.leave();

        assertThat(in).isEmpty();
        assertThat(list.all()).isEmpty();
        list.start(table);
        assertThat(list.all()).hasSize(2);
    }
}
