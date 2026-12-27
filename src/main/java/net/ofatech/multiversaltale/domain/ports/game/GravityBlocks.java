package net.ofatech.multiversaltale.domain.ports.game;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.result.Result;

public interface GravityBlocks {
    void connect(Rules rules);

    boolean save(Spot block, boolean on);

    default CompletableFuture<Result<Void>> onWorld(Spot block, Supplier<Result<Void>> action) {
        return CompletableFuture.completedFuture(action.get());
    }

    interface Rules {
        boolean mayPlace(Spot block);

        void load(Spot block, boolean on);

        void unload(Spot block);

        void tick(String world);

        void worldClosed(String world);

        View view(PlayerId player, Spot block, Spot feet);

        Result<Void> switchAt(PlayerId player, Spot block, boolean on);
    }

    record View(String power, String room, boolean on, boolean allowed) {}
}
