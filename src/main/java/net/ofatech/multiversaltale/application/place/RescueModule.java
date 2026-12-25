package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Rescued;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;

/** What one floating player can do for another: give air, and pull them along. */
@AutoService(FeatureModule.class)
public final class RescueModule implements FeatureModule {

    private static final double REACH = 4;

    private final Bodies bodies;
    private final DriftModule drifting;
    private final CallModule calls;
    private final DangerModule dangers;

    /** The suit of everyone who wears one, as of their last turn. */
    private final Map<PlayerId, Suit> suits = new ConcurrentHashMap<>();

    /** Who is about to give air to whom, and air on its way; a suit is only changed on its wearer's turn. */
    private final Map<PlayerId, PlayerId> giving = new ConcurrentHashMap<>();

    private final Map<PlayerId, Double> coming = new ConcurrentHashMap<>();

    private Subscription leaving = () -> {};
    private final EventPublisher events;

    public RescueModule(
            Bodies bodies, DriftModule drifting, CallModule calls, DangerModule dangers, EventPublisher events) {
        this.events = events;
        this.bodies = bodies;
        this.drifting = drifting;
        this.calls = calls;
        this.dangers = dangers;
    }

    enum Answer {
        SHARED,
        PULLING,
        LET_GO,
        NOT_FLOATING,
        TOO_FAR,
        NO_SUIT,
        NOTHING_TO_SHARE,
        NOT_CALLING,
        BEING_PULLED,
        CIRCLE,
        NOT_HELPING
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
        leaving = context.events().subscribe(PlayerLeft.class, event -> {
            PlayerId player = event.player().id();
            suits.remove(player);
            giving.remove(player);
            coming.remove(player);
        });
    }

    @Override
    public void shutdown() {
        leaving.close();
    }

    Answer shareAir(PlayerId from, PlayerId to) {
        Answer no = outOfReach(from, to);
        if (no != null) {
            return no;
        }
        Suit mine = suits.get(from);
        Suit theirs = suits.get(to);
        if (mine == null || theirs == null) {
            return Answer.NO_SUIT;
        }
        if (share(mine, theirs) <= 0) {
            return Answer.NOTHING_TO_SHARE;
        }
        giving.put(from, to);
        return Answer.SHARED;
    }

    Answer pull(PlayerId from, PlayerId to) {
        Answer no = outOfReach(from, to);
        if (no != null) {
            return no;
        }
        // Or it would be a way to kidnap.
        if (!calls.calling(to) && !dangers.passedOut(to)) {
            return Answer.NOT_CALLING;
        }
        return switch (drifting.tow(to, from)) {
            case BY_ANOTHER -> Answer.BEING_PULLED;
            case CIRCLE -> Answer.CIRCLE;
            case STARTED -> {
                rescued(to, from);
                yield Answer.PULLING;
            }
        };
    }

    private void rescued(PlayerId player, PlayerId by) {
        if (calls.firstHelp(player, by)) {
            events.announce(new Rescued(player, by));
        }
    }

    /** Ends what this player is doing to another, or what is being done to them. */
    Answer letGo(PlayerId player) {
        Set<PlayerId> freed = drifting.stopTowing(player);
        // Only their own word ends their call, or anybody within reach could silence it. Reaching safety ends it
        // anyway.
        if (freed.contains(player)) {
            calls.rescued(player);
        }
        return freed.isEmpty() ? Answer.NOT_HELPING : Answer.LET_GO;
    }

    private Answer outOfReach(PlayerId from, PlayerId to) {
        if (from.equals(to) || dangers.passedOut(from) || drifting.drift(from).isEmpty()) {
            return Answer.NOT_FLOATING;
        }
        if (drifting.drift(to).isEmpty()) {
            return Answer.NOT_FLOATING;
        }
        return drifting.within(from, to, REACH) ? null : Answer.TOO_FAR;
    }

    /** Half of the difference, only ever from the fuller suit, and no more than the other can hold. */
    private static double share(Suit from, Suit to) {
        return Math.min((from.gas() - to.gas()) / 2, to.capacity() - to.gas());
    }

    private void turn(LivingBody body) {
        PlayerId player = body.player();
        Suit suit = body.suit().orElse(null);
        if (suit == null || body.dead()) {
            suits.remove(player);
            coming.remove(player);
            giving.remove(player);
            return;
        }
        Double received = coming.remove(player);
        if (received != null) {
            suit = suit.afterBreathing(-Math.min(received, suit.capacity() - suit.gas()));
            body.keepGas(suit.gas());
        }
        PlayerId to = giving.remove(player);
        Suit theirs = to == null ? null : suits.get(to);
        if (theirs != null && outOfReach(player, to) == null && share(suit, theirs) > 0) {
            double amount = share(suit, theirs);
            suit = suit.afterBreathing(amount);
            body.keepGas(suit.gas());
            coming.merge(to, amount, Double::sum);
            rescued(to, player);
        }
        suits.put(player, suit);
    }
}
