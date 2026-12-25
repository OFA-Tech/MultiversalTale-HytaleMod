package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.DangerRating;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.ports.game.DangerRatings;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Asks the mods that offer {@link DangerRating}. ControlCore logs the ones that throw. */
final class ControlCoreDangerRatings implements DangerRatings {

    private final LinksApi links;
    private final Timed<DangerRating> timed;
    /** Counted apart: a good rating would otherwise clear what a bad {@code exposed} has run up. */
    private final Timed<DangerRating> telling;

    private final Failures failures = new Failures();
    private final Log log;
    /** Who last answered stronger, so that only that source is told. Weak: its mod may be unloaded. */
    private final Map<Asked, WeakReference<DangerRating>> stronger = new ConcurrentHashMap<>();

    private record Asked(PlayerId player, String danger) {}

    ControlCoreDangerRatings(LinksApi links, Log log, LongSupplier nanos) {
        this.links = links;
        this.timed = new Timed<>("danger rating", log, nanos);
        this.telling = new Timed<>("\"exposed\" of the danger rating", log, nanos);
        this.log = log;
    }

    static DangerRatings connect(Log log) {
        return new ControlCoreDangerRatings(ControlCoreApi.get().links(), log, System::nanoTime);
    }

    @Override
    public Rating rating(PlayerId player, String danger) {
        Asked key = new Asked(player, danger);
        stronger.remove(key);
        return links.askFirst(DangerRating.class, source -> {
                    Rating found = answer(source, player, danger);
                    if (found == Rating.STRONGER) {
                        stronger.put(key, new WeakReference<>(source));
                    }
                    return found;
                })
                .orElse(Rating.NORMAL);
    }

    @Override
    public void exposed(PlayerId player, String danger, double strength) {
        WeakReference<DangerRating> held = stronger.remove(new Asked(player, danger));
        DangerRating giver = held == null ? null : held.get();
        if (giver == null) {
            return;
        }
        // Through ControlCore, which leaves out a link an admin has switched off since.
        links.askFirst(DangerRating.class, source -> {
            if (source != giver) {
                return null;
            }
            tell(source, player, danger, strength);
            return true;
        });
    }

    private void tell(DangerRating source, PlayerId player, String danger, double strength) {
        try {
            telling.ask(source, danger, told -> {
                told.exposed(player, danger, strength);
                return true;
            });
        } catch (RuntimeException e) {
            // Thrown on to ControlCore, it would ask the next source.
            failures.report(
                    log,
                    source.getClass().getName(),
                    "The danger rating " + source.getClass().getName() + " failed in exposed",
                    e);
        }
    }

    private Rating answer(DangerRating source, PlayerId player, String danger) {
        return timed.ask(source, danger, asked -> asked.rating(player, danger).orElse(null));
    }
}
