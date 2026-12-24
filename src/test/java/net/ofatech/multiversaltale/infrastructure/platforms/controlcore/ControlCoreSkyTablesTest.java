package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.ofatech.controlcore.api.AddonTable;
import net.ofatech.controlcore.api.Clash;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.application.clashes.ClashesService;
import net.ofatech.controlcore.application.runtime.ClashesApiService;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.model.sky.Season;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

class ControlCoreSkyTablesTest {

    private static final SkyEvent STARS = new SkyEvent(
            "test:stars",
            "Falling stars",
            SkyMoment.NIGHT,
            1,
            Set.of(SkyEvent.MAIN_WORLD),
            0,
            Optional.empty(),
            0,
            true);
    private static final SeasonSet ALWAYS = new SeasonSet("test:always", List.of(new Season("one", "One", 1, 1)));

    private final Clashes clashes = new Clashes();
    private final SkyTables tables = ControlCoreSkyTables.of(clashes);

    @Test
    void ofTwoModsWithOneIdTheHigherPriorityWinsInControlCoresOwnTable() {
        EntryTable<SkyEvent> table = ControlCoreSkyTables.of(
                        new ClashesApiService(new ClashesService(null, null, null, null), null))
                .events();
        SkyEvent other = new SkyEvent(
                "test:stars", "Other", SkyMoment.NIGHT, 1, Set.of(SkyEvent.MAIN_WORLD), 0, Optional.empty(), 0, true);

        var high = table.put("b", 5, other);
        table.put("a", 0, STARS);
        assertThat(table.all()).containsExactly(other);

        high.close();
        assertThat(table.all()).containsExactly(STARS);
    }

    @Test
    void oneModThatAddsAnIdTwiceAndClosesOneKeepsTheOtherInControlCoresOwnTable() {
        EntryTable<SkyEvent> table = ControlCoreSkyTables.of(
                        new ClashesApiService(new ClashesService(null, null, null, null), null))
                .events();

        var first = table.put("a", 0, STARS);
        table.put("a", 0, STARS);
        first.close();

        assertThat(table.all()).containsExactly(STARS);
    }

    @Test
    void eachKindHasItsOwnTableWithANameInEveryLanguage() {
        assertThat(clashes.names).containsOnlyKeys("multiversaltale:sky_events", "multiversaltale:seasons");
        for (String language : Lang.LANGUAGES) {
            assertThat(Lang.read(language))
                    .containsKeys(clashes.names.values().stream()
                            .map(name -> name.key().orElseThrow())
                            .toArray(String[]::new));
        }
    }

    @Test
    void anEntryArrivesWithItsModItsIdAndItsPriority() {
        tables.events().put("test", 7, STARS);
        tables.seasons().put("other", -1, ALWAYS);

        assertThat(clashes.puts).containsExactly("test test:stars 7", "other test:always -1");
        assertThat(tables.events().all()).containsExactly(STARS);
        assertThat(tables.seasons().all()).containsExactly(ALWAYS);
    }

    @Test
    void closingTakesTheEntryOut() {
        var put = tables.events().put("test", 0, STARS);
        assertThat(tables.events().all()).isNotEmpty();

        put.close();

        assertThat(tables.events().all()).isEmpty();
    }

    private static final class Clashes implements ClashesApi {

        private final Map<String, Text> names = new HashMap<>();
        private final List<String> puts = new java.util.ArrayList<>();

        @Override
        public ClashesApi actingFor(PlayerId player) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T> AddonTable<T> table(String id, Text name) {
            names.put(id, name);
            Map<String, T> entries = new TreeMap<>();
            return new AddonTable<>() {
                @Override
                public Subscription put(String modId, String entryId, int priority, T entry) {
                    puts.add(modId + " " + entryId + " " + priority);
                    entries.put(entryId, entry);
                    return () -> entries.remove(entryId);
                }

                @Override
                public Optional<T> find(String entryId) {
                    return Optional.ofNullable(entries.get(entryId));
                }

                @Override
                public Map<String, T> all() {
                    return Map.copyOf(entries);
                }
            };
        }

        @Override
        public List<Clash> list() {
            return List.of();
        }
    }
}
