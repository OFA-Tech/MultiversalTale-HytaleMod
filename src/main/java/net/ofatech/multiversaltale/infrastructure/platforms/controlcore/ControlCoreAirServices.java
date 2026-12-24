package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.AirMaker;
import net.ofatech.multiversaltale.api.AirTight;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;

/** Asks every mod that offers {@link AirTight} or {@link AirMaker}. ControlCore logs the ones that fail. */
record ControlCoreAirServices(LinksApi links) implements AirServices {

    static AirServices connect() {
        return new ControlCoreAirServices(ControlCoreApi.get().links());
    }

    @Override
    public List<Tightness> holdsAir(String block) {
        return links.askAll(AirTight.class, mod -> mod.holdsAir(block)).values();
    }

    @Override
    public Optional<Integer> airLimit(String world, Cell machine) {
        return links.askAll(AirMaker.class, mod -> mod.airLimit(world, machine)).values().stream()
                .flatMap(Optional::stream)
                .max(Comparator.naturalOrder());
    }
}
