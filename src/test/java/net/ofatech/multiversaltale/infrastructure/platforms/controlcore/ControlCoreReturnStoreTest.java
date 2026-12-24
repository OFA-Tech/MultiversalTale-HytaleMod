package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.api.PlayerDataApi;
import net.ofatech.controlcore.api.Save;
import net.ofatech.controlcore.api.SavesApi;
import net.ofatech.controlcore.domain.result.Error;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreReturnStoreTest {

    private static final Spot HOME = new Spot("default", 1.5, 64, -2.25);

    private final PlayerId player = PlayerId.of(UUID.randomUUID());
    private String saved;
    private String onDisk;
    private boolean locked;
    private boolean diskFull;
    private final RecordingLog log = new RecordingLog();
    private final ControlCoreReturnStore store = new ControlCoreReturnStore(
            fake(SavesApi.class, () -> new Value()),
            fake(PlayerDataApi.class, () -> {
                saved = null;
                return null;
            }),
            log);

    @Test
    void readsBackWhatItSaved() {
        assertThat(store.find(player)).isEmpty();

        assertThat(store.save(player, HOME)).isTrue();

        assertThat(store.find(player)).contains(HOME);
    }

    @Test
    void aPointIsOnDiskOnceItCountsAsSaved() {
        store.save(player, HOME);

        assertThat(onDisk).isNotNull().isEqualTo(saved);
    }

    @Test
    void aPointThatDoesNotReachTheDiskIsNotSaved() {
        diskFull = true;

        assertThat(store.save(player, HOME)).isFalse();
    }

    @Test
    void erases() {
        store.save(player, HOME);

        store.erase(player);

        assertThat(store.find(player)).isEmpty();
    }

    @Test
    void anErasedPointIsGoneFromTheDiskToo() {
        store.save(player, HOME);

        store.erase(player);

        assertThat(onDisk).isNull();
    }

    @Test
    void erasingGoesOnWhenTheDiskRefuses() {
        store.save(player, HOME);
        diskFull = true;

        store.erase(player);

        assertThat(store.find(player)).isEmpty();
        assertThat(log.contains("WARN The return point")).isTrue();
    }

    @Test
    void aProtectedSaveIsNeitherWrittenNorErased() {
        saved = "newer";
        locked = true;

        assertThat(store.save(player, HOME)).isFalse();
        store.erase(player);

        assertThat(store.find(player)).isEmpty();
        assertThat(saved).isEqualTo("newer");
    }

    @Test
    void contentThatIsNotAPointCountsAsNone() {
        saved = "{}";
        assertThat(store.find(player)).isEmpty();

        saved = "[1]";
        assertThat(store.find(player)).isEmpty();
    }

    private static <T> T fake(Class<T> api, java.util.function.Supplier<Object> answer) {
        return api.cast(Proxy.newProxyInstance(
                api.getClassLoader(), new Class<?>[] {api}, (proxy, method, arguments) -> answer.get()));
    }

    private final class Value implements Save {

        @Override
        public Optional<String> read() {
            return locked ? Optional.empty() : Optional.ofNullable(saved);
        }

        @Override
        public Result<Void> write(String json) {
            if (locked) {
                return Result.failure(Error.failure("Saves.Protected", "protected"));
            }
            saved = json;
            return Result.success();
        }

        @Override
        public Result<Void> flush() {
            if (diskFull) {
                return Result.failure(Error.failure("Saves.Failed", "disk full"));
            }
            onDisk = saved;
            return Result.success();
        }

        @Override
        public State state() {
            return locked ? State.NEWER : State.CURRENT;
        }
    }
}
