package net.ofatech.multiversaltale.domain.ports.game;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/** A player's body during one turn of {@link Bodies}. Not to be kept after it. */
public interface LivingBody extends SuitWearer {

    Spot head();

    /** Says when the server last teleported this player; only a change of it means anything. Empty if never. */
    OptionalLong lastTeleport();

    /** Whether the head is in neither a liquid nor a block. Says nothing about the place's air. */
    boolean headInAir();

    /** Whether the player's feet are in water; false where the cell or section is not loaded, or the read fails. */
    boolean feetInWater();

    /** The biome the player is in; empty where Hytale tells none. */
    default Optional<String> biome() {
        return Optional.empty();
    }

    boolean dead();

    /** The world's own death mode can clear the death component without an ordinary respawn. */
    default boolean inWorldDeathMode() {
        return false;
    }

    /** No in Creative mode and for protected players. */
    boolean canBeHurt();

    /** Direction with length 1; empty at night. */
    Optional<Vec> toSun();

    /** Whether a full block is in this direction, up to 64 blocks from the head. Only looks at loaded blocks. */
    boolean blockTowards(Vec direction);

    /** Full blocks in the column above the head, counted up to {@code most}. Only looks at loaded blocks. */
    int fullBlocksAbove(int most);

    /** Whether the player could touch a block from here. Only looks at loaded blocks. */
    boolean blockInReach();

    /** Whether rain would reach the player's head: nothing solid is above. Glass and other see-through blocks let it in. */
    boolean openSky();

    /** The height of the highest block of this column; empty where the column is not loaded. */
    OptionalDouble ground(double x, double z);

    /** Shows and sounds it to whoever is near; false if this server cannot show it. */
    boolean show(Sign sign, Spot at);

    /** Harm that no meter counts. @param death the text of a death by it */
    void strike(String death, double share);

    /** Whether frostbite, ours or an earlier turn's, is slowing the player. */
    boolean frozen();

    /** Slows the player for a moment; it ends alone. */
    void slow();

    /** Lightning's spot and hit; a meteor's spot with its falling streak, and its crash; a tornado's column. */
    enum Sign {
        MARK,
        STRIKE,
        METEOR,
        CRASH,
        WHIRL
    }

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
