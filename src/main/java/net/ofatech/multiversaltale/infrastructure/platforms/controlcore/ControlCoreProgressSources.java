package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.ProgressSource;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.component.StrikeCount;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.ProgressSources;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Asks every mod that offers {@link ProgressSource}. ControlCore logs the ones that throw. */
final class ControlCoreProgressSources implements ProgressSources {

    private static final long SLOW = Duration.ofMillis(10).toNanos();

    private final LinksApi links;
    private final Log log;
    private final LongSupplier nanos;
    private final Failures failures = new Failures();
    /** By object, so a mod that is loaded again starts afresh. */
    private final Map<ProgressSource, StrikeCount> strikes = Collections.synchronizedMap(new WeakHashMap<>());

    ControlCoreProgressSources(LinksApi links, Log log, LongSupplier nanos) {
        this.links = links;
        this.log = log;
        this.nanos = nanos;
    }

    static ProgressSources connect(Log log) {
        return new ControlCoreProgressSources(ControlCoreApi.get().links(), log, System::nanoTime);
    }

    @Override
    public Optional<Boolean> reached(String name, PlayerId player) {
        List<Boolean> answers = List.copyOf(links.askAll(ProgressSource.class, source -> ask(source, name, player))
                .values());
        return answers.isEmpty() ? Optional.empty() : Optional.of(answers.contains(true));
    }

    /** Null, which is no answer, for a source that is switched off or does not know the name. */
    private Boolean ask(ProgressSource source, String name, PlayerId player) {
        StrikeCount count = strikes.computeIfAbsent(source, unused -> new StrikeCount());
        if (count.off()) {
            return null;
        }
        long start = nanos.getAsLong();
        boolean good = false;
        try {
            Boolean answer = source.reached(player, name).orElse(null);
            good = nanos.getAsLong() - start <= SLOW;
            return answer;
        } catch (Error e) {
            // ControlCore logs exceptions, but an Error would end the player's whole turn.
            failures.report(
                    log,
                    source.getClass().getName(),
                    "The progress source " + source.getClass().getName() + " is broken",
                    e);
            return null;
        } finally {
            if (count.count(good)) {
                log.warn("The progress source " + source.getClass().getName() + " is not asked again until its mod is"
                        + " loaded again or the server restarts: " + StrikeCount.OUT
                        + " calls in a row threw or took more than 10 ms");
            }
        }
    }
}
