package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.api.PlayerDataApi;
import net.ofatech.controlcore.api.Save;
import net.ofatech.controlcore.api.SavesApi;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCorePlayerKeepTest {

    private final PlayerId player = PlayerId.of(UUID.randomUUID());
    private final Map<String, String> data = new HashMap<>();
    private final RecordingLog log = new RecordingLog();
    private final ControlCorePlayerKeep keep = new ControlCorePlayerKeep(
            fake(SavesApi.class, (method, arguments) -> value(slot(arguments[0], (String) arguments[2]))),
            fake(PlayerDataApi.class, (method, arguments) -> switch (method) {
                case "get" -> Optional.ofNullable(data.get(slot(arguments[0], (String) arguments[2])));
                case "put" -> {
                    data.put(slot(arguments[0], (String) arguments[2]), (String) arguments[3]);
                    yield null;
                }
                default -> {
                    data.remove(slot(arguments[0], (String) arguments[2]));
                    yield null;
                }
            }),
            log);

    @Test
    void readsBackWhatItWroteAndErasesWithAnEmptyMap() {
        keep.write(player, "meters", Map.of("a:b", 0.5));
        assertThat(keep.read(player, "meters")).containsExactly(Map.entry("a:b", 0.5));

        keep.write(player, "meters", Map.of());

        assertThat(data).isEmpty();
    }

    @Test
    void whatCannotBeReadIsKeptAsideAndNeverWrittenOver() {
        for (String bad : new String[] {"[1]", "{\"x\":\"far\"}", "{\"x\":null}"}) {
            data.put("drift", bad);
            assertThat(keep.read(player, "drift")).isEmpty();
        }
        keep.write(player, "drift", Map.of("x", 1.0));

        assertThat(data)
                .containsEntry("drift_damaged", "[1]")
                .containsEntry("drift_damaged_2", "{\"x\":\"far\"}")
                .containsEntry("drift_damaged_3", "{\"x\":null}")
                .containsEntry("drift", "{\"x\":1.0}");
        assertThat(log.contains("WARN The saved drift")).isTrue();
    }

    @Test
    void notANumberAndInfinityAreNeverKeptAndReadAsNone() {
        keep.write(player, "drift", Map.of("x", Double.NaN, "y", Double.POSITIVE_INFINITY, "z", 1.0));
        assertThat(data).containsEntry("drift", "{\"z\":1.0}");

        data.put("drift", "{\"x\":NaN,\"y\":-Infinity,\"z\":2.0}");
        assertThat(keep.read(player, "drift")).containsExactly(Map.entry("z", 2.0));

        keep.write(player, "drift", Map.of("x", Double.NaN));
        assertThat(data).isEmpty();
    }

    @Test
    void oneDamagedPlayerDoesNotHarmAnother() {
        PlayerId other = PlayerId.of(UUID.randomUUID());
        keep.write(other, "meters", Map.of("a:b", 0.5));
        data.put("meters", "[1]");

        assertThat(keep.read(player, "meters")).isEmpty();
        assertThat(keep.read(other, "meters")).containsExactly(Map.entry("a:b", 0.5));
    }

    /** Where a value of this player is in {@link #data}; the test's own player goes by the key alone. */
    private String slot(Object who, String key) {
        boolean own = who.equals(net.ofatech.controlcore.domain.model.PlayerId.of(player.value()));
        return own ? key : who + key;
    }

    @Test
    void oneFlushCoversEverythingWritten() {
        keep.flush();
        assertThat(flushed).isZero();

        keep.write(player, "meters", Map.of("a:b", 0.5));
        keep.write(player, "drift", Map.of("x", 1.0));
        // Writing is called from world threads: only a flush may write the file.
        assertThat(flushed).isZero();
        keep.flush();
        keep.flush();

        assertThat(flushed).isEqualTo(1);
    }

    private int flushed;

    private Save value(String key) {
        return fake(Save.class, (method, arguments) -> switch (method) {
            case "read" -> Optional.ofNullable(data.get(key));
            case "write" -> {
                data.put(key, (String) arguments[0]);
                yield Result.success();
            }
            default -> {
                flushed++;
                yield Result.success();
            }
        });
    }

    private interface Answer {
        Object to(String method, Object[] arguments);
    }

    private static <T> T fake(Class<T> api, Answer answer) {
        return api.cast(Proxy.newProxyInstance(
                api.getClassLoader(),
                new Class<?>[] {api},
                (proxy, method, arguments) -> answer.to(method.getName(), arguments)));
    }
}
