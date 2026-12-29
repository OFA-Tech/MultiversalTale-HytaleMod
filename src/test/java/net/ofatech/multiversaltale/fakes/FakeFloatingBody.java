package net.ofatech.multiversaltale.fakes;

import java.util.List;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.GravityLanding;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.game.FloatingBody;

public final class FakeFloatingBody implements FloatingBody {

    public boolean drawnBlocky;

    public String world = "test_space";
    public Vec position = Vec.ZERO;
    public Vec ownSpeed = Vec.ZERO;
    public Vec hit = Vec.ZERO;
    public boolean canFloat = true;
    public boolean standing;
    public Vec moving;
    public int stops;
    public int brakes;
    public final GravityLanding landing = new GravityLanding();
    private final PlayerId player;

    public FakeFloatingBody(PlayerId player) {
        this.player = player;
    }

    @Override
    public PlayerId player() {
        return player;
    }

    /** What was last drawn. */
    public List<OpenSpace.Seen> drawn = List.of();

    @Override
    public void show(List<OpenSpace.Seen> bodies, boolean blocky) {
        drawnBlocky = blocky;
        drawn = bodies;
    }

    @Override
    public Spot feet() {
        return new Spot(world, position.x(), position.y(), position.z());
    }

    @Override
    public boolean canFloat() {
        return canFloat;
    }

    @Override
    public boolean standing() {
        if (standing) {
            landing.landed();
        }
        return standing;
    }

    @Override
    public Vec ownSpeed() {
        return ownSpeed;
    }

    @Override
    public Vec withHits(Vec speed) {
        return speed.plus(hit);
    }

    @Override
    public void move(Vec speed) {
        moving = speed;
    }

    public Spot movedTo;

    @Override
    public void moveTo(Spot spot) {
        movedTo = spot;
        position = new Vec(spot.x(), spot.y(), spot.z());
    }

    public double turned;
    public boolean refusesToMove;

    @Override
    public void carry(Spot spot, double turn) {
        movedTo = spot;
        turned = turn;
        if (refusesToMove) {
            return;
        }
        position = new Vec(spot.x(), spot.y(), spot.z());
    }

    @Override
    public void brakeForWeight() {
        brakes++;
        landing.braked();
        ownSpeed = Vec.ZERO;
        stop();
    }

    @Override
    public void releaseWeight() {
        landing.released();
    }

    @Override
    public void stop() {
        moving = null;
        stops++;
    }
}
