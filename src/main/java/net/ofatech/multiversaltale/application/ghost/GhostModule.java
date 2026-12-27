package net.ofatech.multiversaltale.application.ghost;

import com.google.auto.service.AutoService;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.api.GhostsApi.Revived;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.GhostEntering;
import net.ofatech.multiversaltale.domain.event.GhostLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.ActGuards;
import net.ofatech.multiversaltale.domain.ports.game.Claims;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Death;
import net.ofatech.multiversaltale.domain.ports.game.HelixCoreOffers;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;

/** Connects the ghost rules to the game. Without our settings, kept data or claims there are no ghosts. */
@AutoService(FeatureModule.class)
public final class GhostModule implements FeatureModule {

    private final GhostBodies bodies;
    private final Places places;
    private Ghosts ghosts;
    private Subscription blocks = () -> {};
    private Subscription acts = () -> {};

    /** Whether the death happened in an active hidden layer. */
    private volatile Predicate<Death> inLayer = death -> false;

    private final EventPublisher events;
    private final EventAsker entering;

    public GhostModule(GhostBodies bodies, EventPublisher events, EventAsker entering, Places places) {
        this.entering = entering;
        this.events = events;
        this.bodies = bodies;
        this.places = places;
    }

    /** Set by RealmModule once both are constructed, to keep the dependency graph acyclic. */
    public void setInLayer(Predicate<Death> inLayer) {
        this.inLayer = inLayer;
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
        Function<Death, Optional<String>> realmOfDeath = death -> {
            if (!settings.realmsDead()) {
                return Optional.empty();
            }
            // A death inside any realm (own land or hidden layer) matches nothing: no loop.
            if (inLayer.test(death)
                    || places.in(death.at().world())
                            .flatMap(PlaceSheet::realmPlayersMayEnter)
                            .isPresent()) {
                return Optional.empty();
            }
            return places.deathRealm().map(PlaceSheet::id);
        };
        ghosts = new Ghosts(
                () -> new Ghosts.Rules(settings.ghosts(), settings.ghostRange(), settings.ghostMinutes()),
                claims,
                keep,
                player -> events.announce(new GhostLeft(player)),
                context.capabilities()
                        .find(HelixCoreOffers.class)
                        .<Predicate<UUID>>map(offers -> offers::answeredFor)
                        .orElse(body -> false),
                player -> entering.cancelledNow(
                        GhostEntering.class, () -> new GhostEntering(player), GhostEntering::cancelled),
                realmOfDeath,
                context.log());
        bodies.onDeath(ghosts::mayBecome, ghosts::became, ghosts::noteDeathRealm);
        bodies.everySecond(ghosts::turn);
        bodies.atJoin(ghosts::isGhost);
        bodies.onLost(ghosts::end);
        blocks = context.capabilities()
                .find(BlockRefusals.class)
                .map(refusals -> refusals.guard(player -> !isGhost(player)))
                .orElse(blocks);
        acts = context.capabilities()
                .find(ActGuards.class)
                .map(guards -> guards.guard(this::isGhost, "multiversaltale.ghost.held", "ghost"))
                .orElse(acts);
    }

    public boolean isGhost(PlayerId player) {
        return ghosts != null && ghosts.isGhost(player);
    }

    /** The realm a death was sent to, remembered at death; empty if none. */
    public Optional<String> deathRealm(PlayerId player) {
        return ghosts != null ? ghosts.deathRealm(player) : Optional.empty();
    }

    /** Forget the remembered death realm once the trip has been handled. */
    public void clearDeathRealm(PlayerId player) {
        if (ghosts != null) {
            ghosts.clearDeathRealm(player);
        }
    }

    /** Ends the player's ghost at their own wish. False if they are none. */
    public boolean comeBack(PlayerId player) {
        if (!isGhost(player)) {
            return false;
        }
        bodies.revive(player, () -> ghosts.end(player));
        return true;
    }

    CompletableFuture<Revived> revive(PlayerId player) {
        if (!bodies.online(player)) {
            return CompletableFuture.completedFuture(Revived.NOT_ONLINE);
        }
        if (!isGhost(player)) {
            return CompletableFuture.completedFuture(Revived.NOT_A_GHOST);
        }
        // Still a ghost after a no: they left, or the game would not let them out.
        return bodies.revive(player, () -> ghosts.end(player))
                .thenApply(done -> done ? Revived.REVIVED : isGhost(player) ? Revived.NOT_ONLINE : Revived.NOT_A_GHOST);
    }

    @Override
    public void shutdown() {
        blocks.close();
        acts.close();
        bodies.release();
    }
}
