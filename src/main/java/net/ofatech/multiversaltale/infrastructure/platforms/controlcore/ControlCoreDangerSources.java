package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.DangerSource;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * Asks every mod that offers {@link DangerSource}. ControlCore logs the ones that fail. A source that fails or is slow
 * several times in a row is not asked again: until a restart, or until its mod offers a new one.
 */
final class ControlCoreDangerSources implements DangerSources {

    private static final long SLOW = Duration.ofMillis(10).toNanos();
    private static final int STRIKES = 5;
    private static final long PAUSE = Duration.ofMinutes(1).toNanos();

    private final LinksApi links;
    private final Log log;
    private final Failures failures = new Failures();
    private final LongSupplier nanos;
    private final Map<DangerSource, Integer> strikes = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<DangerSource, Long> offUntil = Collections.synchronizedMap(new WeakHashMap<>());
    private final Set<DangerSource> warned =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    ControlCoreDangerSources(LinksApi links, Log log, LongSupplier nanos) {
        this.links = links;
        this.log = log;
        this.nanos = nanos;
    }

    static DangerSources connect(Log log) {
        return new ControlCoreDangerSources(ControlCoreApi.get().links(), log, System::nanoTime);
    }

    @Override
    public List<Double> strengths(String danger, PlayerId player, Spot spot) {
        return links.askAll(DangerSource.class, source -> ask(source, danger, player, spot))
                .values();
    }

    /** Null, which is no answer, for a source that is switched off. */
    private Double ask(DangerSource source, String danger, PlayerId player, Spot spot) {
        Long until = offUntil.get(source);
        if (until != null && nanos.getAsLong() - until < 0) {
            return null;
        }
        long start = nanos.getAsLong();
        boolean good = false;
        try {
            double strength = source.strength(danger, player, spot);
            good = nanos.getAsLong() - start <= SLOW;
            failures.worked(source.getClass().getName());
            return strength;
        } catch (Error e) {
            // ControlCore logs exceptions, but an Error would end the player's whole turn.
            failures.report(
                    log,
                    source.getClass().getName(),
                    "The danger source " + source.getClass().getName() + " is broken. It counts as 0",
                    e);
            return null;
        } finally {
            if (good) {
                strikes.remove(source);
            } else if (strikes.merge(source, 1, Integer::sum) >= STRIKES) {
                offUntil.put(source, nanos.getAsLong() + PAUSE);
                if (warned.add(source)) {
                    log.warn("The danger source " + source.getClass().getName() + " is asked only once a minute: "
                            + STRIKES + " times in a row it failed or took more than 10 ms");
                }
            }
        }
    }
}
