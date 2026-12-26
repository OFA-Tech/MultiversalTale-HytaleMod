package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.RadiationOffers;
import net.ofatech.multiversaltale.domain.ports.game.RadiationPace;
import net.ofatech.sciencecore.api.PlaceRadiation;
import net.ofatech.sciencecore.api.RadiationSuit;
import net.ofatech.sciencecore.api.ScienceCoreApi;
import net.ofatech.sciencecore.domain.event.RadiationCleared;

/** The link with ScienceCore's radiation dose, with its own switch for admins. */
final class ControlCoreScienceCore {

    private ControlCoreScienceCore() {}

    static RadiationPace pace() {
        return rate -> ScienceCoreApi.get().radiation().barRate(rate);
    }

    static RadiationOffers connect() {
        return offers(
                ControlCoreApi.get().links(),
                listener -> ScienceCoreApi.get()
                        .events()
                        .subscribe(
                                RadiationCleared.class,
                                event -> listener.accept(event.player().value()))::close);
    }

    /** @param whenCleared listens for cleared doses and returns how to stop */
    static RadiationOffers offers(LinksApi links, Function<Consumer<UUID>, Runnable> whenCleared) {
        return source -> {
            var link = links.register(new Link(
                    "multiversaltale:sciencecore",
                    Text.key("multiversaltale.links.sciencecore", "Link with ScienceCore"),
                    Text.key(
                            "multiversaltale.links.sciencecore.desc",
                            "The radiation of places and what suits stop count for ScienceCore's radiation dose."),
                    List.of(new Link.Needs("OFATech:ScienceCore", "")),
                    context -> {
                        context.offer(
                                PlaceRadiation.class,
                                0,
                                player -> source.millisievertPerDay(PlayerId.of(player.value())));
                        context.offer(
                                RadiationSuit.class,
                                0,
                                (player, kind) -> source.suitCover(PlayerId.of(player.value())));
                        context.onStop(whenCleared.apply(id -> source.cleared(PlayerId.of(id))));
                    }));
            return link::close;
        };
    }
}
