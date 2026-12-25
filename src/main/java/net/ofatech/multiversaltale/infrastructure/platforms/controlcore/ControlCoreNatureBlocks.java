package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.BlockChangesApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.domain.model.block.BlockActor;
import net.ofatech.controlcore.domain.model.block.BlockSpot;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.NatureBlocks;

/** ControlCore asks the claims, the admin's settings and other mods before each change. */
public final class ControlCoreNatureBlocks implements NatureBlocks {

    private static final BlockActor NATURE = BlockActor.nature("ofatech.multiversaltale");

    private final BlockChangesApi blocks;

    public ControlCoreNatureBlocks(BlockChangesApi blocks) {
        this.blocks = blocks;
    }

    static NatureBlocks connect() {
        return new ControlCoreNatureBlocks(ControlCoreApi.get().blockChanges());
    }

    @Override
    public Changed remove(Spot block) {
        var prepared = blocks.prepareBreak(NATURE, at(block));
        // What the block would drop is left out: a crater gives nothing but its ore.
        return changed(prepared.isFailure() ? prepared : prepared.value().finish());
    }

    @Override
    public Changed place(Spot block, String id) {
        return changed(blocks.place(NATURE, at(block), id, 0));
    }

    private static BlockSpot at(Spot block) {
        return new BlockSpot(block.world(), (int) block.x(), (int) block.y(), (int) block.z());
    }

    private static Changed changed(Result<?> result) {
        if (result.isSuccess()) {
            return Changed.DONE;
        }
        return switch (result.error().code()) {
            case "Blocks.Busy" -> Changed.BUSY;
            case "Blocks.WrongThread" -> Changed.WRONG_THREAD;
            case "Blocks.NotLoaded" -> Changed.NOT_LOADED;
            case "Blocks.TurnedOff" -> Changed.OFF;
            default -> Changed.REFUSED;
        };
    }
}
