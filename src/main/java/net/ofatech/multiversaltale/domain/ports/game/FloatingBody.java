package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;

/** A player during one turn of {@link Floating}. Not to be kept after it. Speeds are in blocks/s. */
public interface FloatingBody {

    PlayerId player();

    Spot feet();

    /** Draws these planets and moons for this player alone, and takes away any drawn before that are not among them. */
    void show(List<OpenSpace.Seen> bodies, boolean blocky);

    /** No while something else carries or holds the player: ground, water, a seat, flight, or death. */
    boolean canFloat();

    boolean standing();

    /** How the player moves by themselves, before we first move them. */
    Vec ownSpeed();

    /** This speed changed by the hits and pushes of this tick. */
    Vec withHits(Vec speed);

    /** Has to be called every tick to keep the player moving like this. */
    void move(Vec speed);

    /** Puts the player there, standing still. */
    void moveTo(Spot spot);

    /**
     * Puts the player there as they are, with whatever they ride: nothing stops, and speed and view turn by {@code turn}
     * radians around the upward axis, from x toward z.
     */
    void carry(Spot spot, double turn);

    /** Gives the player back to Hytale's own movement. */
    void stop();

    void brakeForWeight();

    void releaseWeight();
}
