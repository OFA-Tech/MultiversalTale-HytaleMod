package net.ofatech.multiversaltale.domain.model.space;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.ofatech.multiversaltale.domain.model.danger.Suit;

/**
 * Whether a floating player has been without any way to move for long enough to give up.
 *
 * @param seconds without a way to move, in a row
 */
public record Stranded(double seconds) {

    public static final Stranded NOT = new Stranded(0);

    private static final double NEEDED = 10;

    /** @param otherWays each asks another mod whether the player can still move; one that fails counts as no answer */
    public static boolean helpless(
            boolean floating,
            boolean blockInReach,
            boolean passedOut,
            Suit suit,
            List<? extends BooleanSupplier> otherWays) {
        if (!floating || blockInReach) {
            return false;
        }
        return passedOut || !suit.canPush() && otherWays.stream().noneMatch(Stranded::says);
    }

    public Stranded after(boolean helpless, double passed) {
        return helpless ? new Stranded(seconds + passed) : NOT;
    }

    public boolean now() {
        return seconds >= NEEDED;
    }

    private static boolean says(BooleanSupplier otherWay) {
        try {
            return otherWay.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
