package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.DangerSource;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;

/** Asks every mod that offers {@link DangerSource}. ControlCore logs the ones that fail. */
record ControlCoreDangerSources(LinksApi links) implements DangerSources {

    static DangerSources connect() {
        return new ControlCoreDangerSources(ControlCoreApi.get().links());
    }

    @Override
    public List<Double> strengths(String danger, PlayerId player, Spot spot) {
        return links.askAll(DangerSource.class, mod -> mod.strength(danger, player, spot))
                .values();
    }
}
