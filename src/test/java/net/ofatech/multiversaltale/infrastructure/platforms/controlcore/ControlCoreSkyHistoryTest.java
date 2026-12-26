package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.api.HistoryApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.controlcore.domain.result.Error;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreSkyHistoryTest {

    private final PlayerId admin = new PlayerId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private final RecordingLog log = new RecordingLog();
    private final List<String> entries = new ArrayList<>();
    private Result<Long> answer = Result.success(1L);
    private RuntimeException thrown;
    private LinkageError old;

    private final ControlCoreSkyHistory history = new ControlCoreSkyHistory(
            new HistoryApi() {
                @Override
                public Result<Long> record(
                        String modId,
                        Optional<net.ofatech.controlcore.domain.model.PlayerId> player,
                        String target,
                        Text what,
                        String before,
                        String after,
                        boolean adminOnly,
                        String undoData) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public Result<Long> record(
                        String modId,
                        Optional<net.ofatech.controlcore.domain.model.PlayerId> player,
                        String target,
                        Text what,
                        String before,
                        String after,
                        boolean adminOnly) {
                    if (old != null) {
                        throw old;
                    }
                    if (thrown != null) {
                        throw thrown;
                    }
                    entries.add(modId + " " + player.orElseThrow().value() + " " + target + " "
                            + what.key().orElseThrow() + " " + what.fallback() + " " + what.params() + " " + adminOnly);
                    return answer;
                }

                @Override
                public net.ofatech.controlcore.domain.event.Subscription onRollback(String modId, UndoHandler handler) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public HistoryApi actingFor(net.ofatech.controlcore.domain.model.PlayerId player) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public List<Change> list(Optional<Kind> kind, String search, int limit) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public Result<String> rollback(long id) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public Result<String> clearOlderThan(int days) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public Result<String> clearAll() {
                    throw new UnsupportedOperationException();
                }
            },
            log);

    @Test
    void anEntryNamesThePlayerTheWorldAndTheEvent() {
        history.started(admin, "default", "test:a");
        history.stopped(admin, "default", "test:a");

        String who = "OFATech:MultiversalTale " + admin.value() + " world:default multiversaltale.history.";
        assertThat(entries)
                .containsExactly(
                        who + "sky_started Started the sky event {event} {event=test:a} false",
                        who + "sky_stopped Stopped the sky event {event} {event=test:a} false");
    }

    @Test
    void aRefusedEntryIsLoggedAndNothingElseHappens() {
        answer = Result.failure(Error.conflict("History.TooMany", "too many"));

        history.started(admin, "default", "test:a");

        assertThat(log.lines).anyMatch(line -> line.startsWith("WARN") && line.contains("History.TooMany"));
    }

    @Test
    void anEntryThatThrowsIsLoggedAndDoesNotReachTheCaller() {
        thrown = new IllegalStateException("boom");

        history.started(admin, "default", "test:a");

        assertThat(log.lines).anyMatch(line -> line.startsWith("WARN") || line.startsWith("ERROR"));
    }

    @Test
    void aHistoryOfAnotherVersionDoesNotReachTheCaller() {
        old = new NoSuchMethodError("record");

        history.started(admin, "default", "test:a");

        assertThat(log.lines).anyMatch(line -> line.startsWith("ERROR"));
    }
}
