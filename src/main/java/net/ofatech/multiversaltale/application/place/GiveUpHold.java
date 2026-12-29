package net.ofatech.multiversaltale.application.place;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

/** The give up slider of a page: giving up is that control held at its end for long enough. */
final class GiveUpHold {

    private static final Duration HOLD = Duration.ofSeconds(3);

    /** After this the control was let go outside the page, which the game may not tell us. */
    private static final Duration LIMIT = Duration.ofSeconds(6);

    private final Clock clock;
    private final GiveUpModule givingUp;
    private volatile Instant since;
    /** The hold ran too long and the slider has not left its end: no new hold starts from there. */
    private volatile boolean overran;

    GiveUpHold(Clock clock, GiveUpModule givingUp) {
        this.clock = clock;
        this.givingUp = givingUp;
    }

    void hold(boolean on) {
        if (!on) {
            forget();
        } else if (!lost() && !overran && since == null) {
            since = clock.now();
        }
    }

    void forget() {
        since = null;
        overran = false;
    }

    boolean holding() {
        return since != null;
    }

    /** True once, for a hold whose end never came. */
    boolean lost() {
        boolean lost = tooLong();
        if (lost) {
            since = null;
            overran = true;
        }
        return lost;
    }

    /** @return the key, after "multiversaltale.", of what to tell the player; empty when nothing was held */
    Optional<String> release(PlayerId player) {
        boolean late = lost() || overran;
        Instant held = since;
        forget();
        if (late) {
            return Optional.of("places.hold.too_long");
        }
        if (held == null) {
            return Optional.empty();
        }
        if (clock.now().isBefore(held.plus(HOLD))) {
            return Optional.of("places.hold.too_short");
        }
        GiveUpModule.Answer answer = givingUp.ask(player);
        if (answer == GiveUpModule.Answer.OK) {
            answer = givingUp.confirm(player);
        }
        return Optional.of("space.giveup."
                + (answer == GiveUpModule.Answer.OK ? "done" : answer.name().toLowerCase(Locale.ROOT)));
    }

    private boolean tooLong() {
        Instant held = since;
        return held != null && !clock.now().isBefore(held.plus(LIMIT));
    }
}
