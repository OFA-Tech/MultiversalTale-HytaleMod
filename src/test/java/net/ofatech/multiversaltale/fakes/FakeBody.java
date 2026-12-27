package net.ofatech.multiversaltale.fakes;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Affliction;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;

public final class FakeBody implements LivingBody {

    public boolean worldDeathMode;

    @Override
    public boolean inWorldDeathMode() {
        return worldDeathMode;
    }

    public final Map<Danger, Double> harm = new HashMap<>();
    public Set<Affliction> afflictions = Set.of();
    public volatile Spot head;
    /** Run once, when the head is next asked for. */
    public Runnable onHead = () -> {};

    public java.util.OptionalLong teleported = java.util.OptionalLong.empty();
    public boolean headInAir = true;
    public boolean feetInWater = false;
    public int feetInWaterReads;
    public boolean dead;
    public String biome;
    public boolean blockInReach;
    public int deaths;
    public boolean canBeHurt = true;
    public boolean inSun;
    /** One direction with a block in it. */
    public Vec wall;

    public boolean night;
    public int looksAtTheSun;
    public double breath;
    public boolean openSky = true;
    public boolean loaded = true;
    public int fullAbove;
    public boolean canShow = true;
    public RuntimeException showBroken;
    public double struck;
    public String struckBy;
    public final java.util.List<Sign> shown = new java.util.ArrayList<>();
    public final java.util.List<Spot> columns = new java.util.ArrayList<>();
    public int slowed;
    public boolean frozen;
    /** The ground's height by x and z; null keeps it just below the head. */
    public java.util.function.DoubleBinaryOperator terrain;

    public Optional<Suit> suit = Optional.empty();
    public int gasWrites;
    public int suitsAsked;
    public int askedAgain;
    private PlayerId player = PlayerId.of(UUID.randomUUID());

    public FakeBody(Spot head) {
        this.head = head;
    }

    public FakeBody player(PlayerId player) {
        this.player = player;
        return this;
    }

    @Override
    public PlayerId player() {
        return player;
    }

    @Override
    public Spot head() {
        Runnable first = onHead;
        onHead = () -> {};
        first.run();
        return head;
    }

    @Override
    public java.util.OptionalLong lastTeleport() {
        return teleported;
    }

    @Override
    public boolean headInAir() {
        return headInAir;
    }

    @Override
    public boolean feetInWater() {
        feetInWaterReads++;
        return feetInWater;
    }

    @Override
    public java.util.Optional<String> biome() {
        return java.util.Optional.ofNullable(biome);
    }

    @Override
    public boolean dead() {
        return dead;
    }

    @Override
    public boolean canBeHurt() {
        return canBeHurt;
    }

    @Override
    public Optional<Vec> toSun() {
        return Optional.of(new Vec(0, 1, 0)).filter(sun -> !night);
    }

    @Override
    public boolean blockTowards(Vec direction) {
        looksAtTheSun++;
        return !inSun || direction.equals(wall);
    }

    @Override
    public int fullBlocksAbove(int most) {
        return Math.min(fullAbove, most);
    }

    @Override
    public boolean blockInReach() {
        return blockInReach;
    }

    @Override
    public boolean openSky() {
        return openSky;
    }

    @Override
    public java.util.OptionalDouble ground(double x, double z) {
        if (!loaded) {
            return java.util.OptionalDouble.empty();
        }
        return java.util.OptionalDouble.of(terrain == null ? head.y() - 2.6 : terrain.applyAsDouble(x, z));
    }

    @Override
    public boolean show(Sign sign, Spot at) {
        if (showBroken != null) {
            throw showBroken;
        }
        if (!canShow) {
            return false;
        }
        shown.add(sign);
        if (sign == Sign.WHIRL) {
            columns.add(at);
        }
        return true;
    }

    @Override
    public void strike(String death, double share) {
        struck += share;
        struckBy = death;
    }

    @Override
    public boolean frozen() {
        return frozen;
    }

    @Override
    public void slow() {
        slowed++;
    }

    @Override
    public void die() {
        deaths++;
    }

    @Override
    public void hurt(Danger danger, double share) {
        harm.merge(danger, share, Double::sum);
    }

    @Override
    public void addBreath(double share) {
        breath += share;
    }

    @Override
    public Optional<Suit> suit() {
        suitsAsked++;
        return suit;
    }

    @Override
    public void keepGas(double seconds) {
        gasWrites++;
        suit = suit.map(worn -> new Suit(worn.covers(), seconds, worn.capacity(), worn.thrusters()));
    }

    @Override
    public void askBreathAgain() {
        askedAgain++;
    }

    @Override
    public void suffer(Set<Affliction> now) {
        afflictions = now;
    }
}
