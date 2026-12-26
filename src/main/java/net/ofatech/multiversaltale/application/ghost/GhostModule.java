package net.ofatech.multiversaltale.application.ghost;

import com.google.auto.service.AutoService;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.api.GhostsApi.Revived;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.GhostEntering;
import net.ofatech.multiversaltale.domain.event.GhostLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Claims;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies;
import net.ofatech.multiversaltale.domain.ports.game.HelixCoreOffers;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;

/** Connects the ghost rules to the game. Without our settings, kept data or claims there are no ghosts. */
@AutoService(FeatureModule.class)
public final class GhostModule implements FeatureModule {

    private final GhostBodies bodies;
    private Ghosts ghosts;
    private Subscription blocks = () -> {};

    private final EventPublisher events;
    private final EventAsker entering;

    public GhostModule(GhostBodies bodies, EventPublisher events, EventAsker entering) {
        this.entering = entering;
        this.events = events;
        this.bodies = bodies;
    }

    @Override
    public void start(ModuleContext context) {
        PlaceSettings settings =
                context.capabilities().find(PlaceSettings.class).orElse(null);
        PlayerKeep keep = context.capabilities().find(PlayerKeep.class).orElse(null);
        Claims claims = context.capabilities().find(Claims.class).orElse(null);
        if (settings == null || keep == null || claims == null) {
            return;
        }
        ghosts = new Ghosts(
                () -> new Ghosts.Rules(settings.ghosts(), settings.ghostRange(), settings.ghostMinutes()),
                claims::mayUse,
                keep,
                player -> events.announce(new GhostLeft(player)),
                context.capabilities()
                        .find(HelixCoreOffers.class)
                        .<Predicate<UUID>>map(offers -> offers::answeredFor)
                        .orElse(body -> false),
                player -> entering.cancelledNow(
                        GhostEntering.class, () -> new GhostEntering(player), GhostEntering::cancelled));
        bodies.onDeath(ghosts::mayBecome, ghosts::became);
        bodies.everySecond(ghosts::turn);
        bodies.atJoin(ghosts::isGhost);
        bodies.onLost(ghosts::end);
        blocks = context.capabilities()
                .find(BlockRefusals.class)
                .map(refusals -> refusals.guard(player -> !isGhost(player)))
                .orElse(blocks);
    }

    public boolean isGhost(PlayerId player) {
        return ghosts != null && ghosts.isGhost(player);
    }

    /** Ends the player's ghost at their own wish. False if they are none. */
    public boolean comeBack(PlayerId player) {
        if (ghosts == null || !ghosts.end(player)) {
            return false;
        }
        bodies.revive(player);
        return true;
    }

    CompletableFuture<Revived> revive(PlayerId player) {
        if (!bodies.online(player)) {
            return CompletableFuture.completedFuture(Revived.NOT_ONLINE);
        }
        if (ghosts == null || !ghosts.end(player)) {
            return CompletableFuture.completedFuture(Revived.NOT_A_GHOST);
        }
        // False also when the ghost's own turn got there first; only a player who left was not respawned.
        return bodies.revive(player)
                .thenApply(done -> done || bodies.online(player) ? Revived.REVIVED : Revived.NOT_ONLINE);
    }

    @Override
    public void shutdown() {
        blocks.close();
        bodies.release();
    }
}
