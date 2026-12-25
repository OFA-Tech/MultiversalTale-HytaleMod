package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.function.LongSupplier;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.DangerRating;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Rating;
import net.ofatech.multiversaltale.domain.ports.game.DangerRatings;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Asks the mods that offer {@link DangerRating}. ControlCore logs the ones that throw. */
final class ControlCoreDangerRatings implements DangerRatings {

    private final LinksApi links;
    private final Timed<DangerRating> timed;

    ControlCoreDangerRatings(LinksApi links, Log log, LongSupplier nanos) {
        this.links = links;
        this.timed = new Timed<>("danger rating", log, nanos);
    }

    static DangerRatings connect(Log log) {
        return new ControlCoreDangerRatings(ControlCoreApi.get().links(), log, System::nanoTime);
    }

    @Override
    public Rating rating(PlayerId player, String danger) {
        return links.askFirst(DangerRating.class, source -> answer(source, player, danger))
                .orElse(Rating.NORMAL);
    }

    @Override
    public void exposed(PlayerId player, String danger, double strength) {
        // The same question again finds the same one: the first with an answer.
        links.askFirst(DangerRating.class, source -> {
            Rating found = answer(source, player, danger);
            if (found == Rating.STRONGER) {
                timed.ask(source, stronger -> {
                    stronger.exposed(player, danger, strength);
                    return found;
                });
            }
            return found;
        });
    }

    private Rating answer(DangerRating source, PlayerId player, String danger) {
        return timed.ask(source, asked -> asked.rating(player, danger).orElse(null));
    }
}
