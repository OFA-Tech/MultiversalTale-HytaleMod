package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.GaveUp;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.space.Stranded;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.ActGuards;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.OtherMovement;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

/** Lets players who float in space without any way to move end it with a normal death. */
@AutoService(FeatureModule.class)
public final class GiveUpModule implements FeatureModule {

    private static final Duration ANSWER_TIME = Duration.ofSeconds(30);

    private final Bodies bodies;
    private final DriftModule drifting;
    private final DangerModule dangers;
    private final Clock clock;

    /** Kept while a player is offline, so logging out does not restart the wait. */
    private final Map<PlayerId, Stranded> waits = new ConcurrentHashMap<>();

    private final Map<PlayerId, Instant> asked = new ConcurrentHashMap<>();

    /** Players who confirmed. They die on their next turn, on their world's thread. */
    private final Set<PlayerId> dying = ConcurrentHashMap.newKeySet();

    private volatile Combat combat = player -> false;
    private volatile OtherMovement otherMovement = player -> false;
    private Subscription leaving = () -> {};
    private Subscription acts = () -> {};
    private final EventPublisher events;

    public GiveUpModule(Bodies bodies, DriftModule drifting, DangerModule dangers, Clock clock, EventPublisher events) {
        this.events = events;
        this.bodies = bodies;
        this.drifting = drifting;
        this.dangers = dangers;
        this.clock = clock;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
        leaving = context.events()
                .subscribe(
                        PlayerLeft.class, event -> forgetAnswer(event.player().id()));
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(Combat.class).ifPresent(found -> combat = found);
        context.capabilities().find(OtherMovement.class).ifPresent(found -> otherMovement = found);
        // The whole of /space stays open: calling, going back and giving up are all one command to ControlCore.
        context.capabilities()
                .find(ActGuards.class)
                .ifPresent(found -> acts = found.guard(this::stranded, "multiversaltale.space.held", "space"));
    }

    @Override
    public void shutdown() {
        leaving.close();
        acts.close();
    }

    enum Answer {
        OK,
        NOT_STRANDED,
        IN_FIGHT,
        NOT_ASKED
    }

    boolean stranded(PlayerId player) {
        return waits.getOrDefault(player, Stranded.NOT).now();
    }

    /** First step: from now on the player has a short time to confirm. */
    Answer ask(PlayerId player) {
        Answer answer = allowed(player);
        if (answer == Answer.OK) {
            asked.put(player, clock.now());
        }
        return answer;
    }

    Answer confirm(PlayerId player) {
        Answer answer = allowed(player);
        if (answer != Answer.OK) {
            return answer;
        }
        Instant question = asked.remove(player);
        if (question == null || !clock.now().isBefore(question.plus(ANSWER_TIME))) {
            return Answer.NOT_ASKED;
        }
        dying.add(player);
        return Answer.OK;
    }

    /** Without the question: whoever calls this has asked the player already. */
    Answer now(PlayerId player) {
        Answer answer = allowed(player);
        if (answer == Answer.OK) {
            dying.add(player);
        }
        return answer;
    }

    private Answer allowed(PlayerId player) {
        if (!stranded(player)) {
            return Answer.NOT_STRANDED;
        }
        return combat.fighting(player) ? Answer.IN_FIGHT : Answer.OK;
    }

    private void turn(LivingBody body) {
        PlayerId player = body.player();
        if (body.dead()) {
            waits.remove(player);
            forgetAnswer(player);
            return;
        }
        Stranded now = waits.getOrDefault(player, Stranded.NOT).after(helpless(body), 1);
        if (now.equals(Stranded.NOT)) {
            waits.remove(player);
        } else {
            waits.put(player, now);
        }
        if (dying.remove(player) && allowed(player) == Answer.OK) {
            body.die();
            events.announce(new GaveUp(player));
        }
    }

    private boolean helpless(LivingBody body) {
        PlayerId player = body.player();
        boolean floating = drifting.drift(player).isPresent();
        BooleanSupplier otherWay = () -> otherMovement.canMove(player);
        return Stranded.helpless(
                floating,
                floating && body.blockInReach(),
                dangers.passedOut(player),
                body.suit().orElse(Suit.NONE),
                List.of(otherWay));
    }

    private void forgetAnswer(PlayerId player) {
        asked.remove(player);
        dying.remove(player);
    }
}
