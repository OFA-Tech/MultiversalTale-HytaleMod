package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/** A player's body during one turn of {@link Bodies}. Not to be kept after it. */
public interface LivingBody extends SuitWearer {

    Spot head();

    /** Whether the head is in neither a liquid nor a block. Says nothing about the place's air. */
    boolean headInAir();

    boolean dead();

    /** No in Creative mode and for protected players. */
    boolean canBeHurt();

    /** Direction with length 1; empty at night. */
    Optional<Vec> toSun();

    /** Whether a full block is in this direction, up to 64 blocks from the head. Only looks at loaded blocks. */
    boolean blockTowards(Vec direction);

    /** Whether the player could touch a block from here. Only looks at loaded blocks. */
    boolean blockInReach();

    /** @param share of full health */
    void hurt(Danger danger, double share);

    /** An ordinary death, which the server's death rules handle. */
    void die();

    /** @param share of a full breath bar; below 0 takes breath away */
    void addBreath(double share);

    /** Makes the game ask again whether this player can breathe. */
    void askBreathAgain();

    /** Replaces what was set before, so an empty set ends everything. */
    void suffer(Set<Affliction> now);
}
