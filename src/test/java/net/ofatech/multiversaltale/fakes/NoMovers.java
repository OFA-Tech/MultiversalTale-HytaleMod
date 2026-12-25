package net.ofatech.multiversaltale.fakes;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.Movers;

/** For tests where nobody travels. */
public final class NoMovers implements Movers {

    @Override
    public Optional<Spot> feet(PlayerId player) {
        return Optional.of(new Spot("default", 0, 0, 0));
    }

    @Override
    public CompletableFuture<Optional<Spot>> near(Spot spot) {
        return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public CompletableFuture<Optional<Spot>> entrance(String world, boolean ground) {
        return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public CompletableFuture<Optional<Spot>> mainEntrance() {
        return CompletableFuture.completedFuture(Optional.empty());
    }

    @Override
    public void whenPlaced(Rule rule) {}

    @Override
    public CompletableFuture<Void> move(PlayerId player, Spot to) {
        return CompletableFuture.failedFuture(new IllegalStateException("Nobody travels here"));
    }
}
