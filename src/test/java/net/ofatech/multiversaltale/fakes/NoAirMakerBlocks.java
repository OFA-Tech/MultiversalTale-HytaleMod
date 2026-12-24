package net.ofatech.multiversaltale.fakes;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerBlocks;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerRules;

/** A game without Air Makers. */
final class NoAirMakerBlocks implements AirMakerBlocks {

    @Override
    public void connect(AirMakerRules rules) {}

    @Override
    public void save(String world, Cell machine, SavedRoom room) {}

    @Override
    public void mark(PlayerId player, String world, List<Cell> way) {}
}
