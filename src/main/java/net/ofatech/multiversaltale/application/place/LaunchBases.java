package net.ofatech.multiversaltale.application.place;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BasePlan;
import net.ofatech.multiversaltale.domain.model.base.BaseResult;
import net.ofatech.multiversaltale.domain.model.base.BaseResult.End;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseSite;
import net.ofatech.multiversaltale.domain.ports.place.LaunchBaseStore;

/**
 * Placing and removing launch bases. Nothing that was there is ever replaced: a base goes into empty space on solid
 * ground, and removing it takes only its own blocks, and only while nothing else was put on it.
 */
public final class LaunchBases {

    /** How far from the middle of a base an admin can be to remove it. */
    private static final int NEAR = 24;

    /** What is asked of the rest of the mod. */
    public interface Around {

        boolean allowed(PlayerId player);

        Optional<Spot> feet(PlayerId player);

        /** Whether a base may stand in this world: one of our places, or the main world. */
        boolean place(String world);

        boolean needsAir(String world);
    }

    private final LaunchBaseSite site;
    private final LaunchBaseStore store;
    private final Around around;
    private final AtomicBoolean busy = new AtomicBoolean();
    /** The claims that protect launch bases; null while no claim provider (such as ControlCore) is bound. */
    private volatile LaunchBaseClaims claims;

    public LaunchBases(LaunchBaseSite site, LaunchBaseStore store, Around around) {
        this.site = site;
        this.store = store;
        this.around = around;
    }

    /** Hands the claims over once the mod that provides them (such as ControlCore) is bound. */
    void claims(LaunchBaseClaims claims) {
        this.claims = claims;
    }

    public boolean allowed(PlayerId player) {
        return around.allowed(player);
    }

    public List<LaunchBase> all() {
        return store.all();
    }

    public CompletableFuture<BaseResult> place(PlayerId admin) {
        return alone(admin, () -> {
            Spot feet = around.feet(admin).orElse(null);
            OptionalInt facing = site.heading(admin);
            if (feet == null || facing.isEmpty()) {
                return done(End.NOT_ONLINE);
            }
            String world = feet.world();
            if (!around.place(world)) {
                return done(End.WRONG_WORLD);
            }
            LaunchBaseClaims now = claims;
            if (now == null) {
                return done(End.CLAIM);
            }
            Cell at = new Cell((int) Math.floor(feet.x()), (int) Math.floor(feet.y()), (int) Math.floor(feet.z()));
            LaunchBase base = new LaunchBase(
                    UUID.randomUUID().toString().substring(0, 8),
                    world,
                    BasePlan.ahead(at, facing.getAsInt()),
                    facing.getAsInt(),
                    around.needsAir(world),
                    LaunchBase.State.PLACING,
                    Optional.empty());
            List<Cell> wanted = new ArrayList<>(BasePlan.room(base));
            wanted.addAll(BasePlan.ground(base));
            return site.read(world, wanted)
                    .thenCompose(
                            read -> read.map(found -> place(base, found, now)).orElseGet(() -> done(End.FAILED)));
        });
    }

    private CompletableFuture<BaseResult> place(
            LaunchBase base, Map<Cell, LaunchBaseSite.Block> found, LaunchBaseClaims now) {
        for (Cell cell : BasePlan.room(base)) {
            String block = found.get(cell).block();
            if (!block.isEmpty()) {
                return done(new BaseResult(End.IN_THE_WAY, block));
            }
        }
        for (Cell cell : BasePlan.ground(base)) {
            if (!found.get(cell).solid()) {
                return done(new BaseResult(End.NO_GROUND, found.get(cell).block()));
            }
        }
        // Saved before anything changes, so a crash from here on is cleaned up at the next start.
        if (!store.keep(base)) {
            return done(End.FAILED);
        }
        Optional<String> claim = now.create(base.claimName(), base.world(), BasePlan.room(base));
        if (claim.isEmpty()) {
            store.forget(base.id());
            return done(End.CLAIM);
        }
        LaunchBase claimed = base.with(LaunchBase.State.PLACING, claim);
        if (!store.keep(claimed)) {
            return takeBack(claimed, now).thenApply(gone -> BaseResult.of(End.FAILED));
        }
        // Looked at again now that only admins can build there, so nothing put there meanwhile is replaced.
        return site.read(base.world(), BasePlan.room(base))
                .thenCompose(read -> read.isPresent()
                                && read.get().values().stream()
                                        .allMatch(block -> block.block().isEmpty())
                        ? site.build(base.world(), BasePlan.parts(base), base.facing())
                        : CompletableFuture.completedFuture(false))
                .exceptionally(failed -> false)
                .thenCompose(built -> built && store.keep(claimed.with(LaunchBase.State.STANDING, claim))
                        ? done(End.PLACED)
                        : takeBack(claimed, now).thenApply(gone -> BaseResult.of(End.FAILED)));
    }

    public CompletableFuture<BaseResult> remove(PlayerId admin, boolean confirmed) {
        return remove(admin, base -> confirmed);
    }

    /** As {@link #remove(PlayerId, boolean)}, but the yes is only for the base it was asked about. */
    public CompletableFuture<BaseResult> removeAsked(PlayerId admin, String asked) {
        return remove(admin, base -> base.id().equals(asked));
    }

    /** The base a remove would take: the nearest one within reach. */
    public Optional<LaunchBase> beside(PlayerId admin) {
        return around.feet(admin)
                .flatMap(feet -> store.all().stream()
                        .filter(base -> base.state() == LaunchBase.State.STANDING
                                && base.world().equals(feet.world())
                                && distance(base, feet) <= NEAR)
                        .min(Comparator.comparingDouble(base -> distance(base, feet))));
    }

    private CompletableFuture<BaseResult> remove(PlayerId admin, Predicate<LaunchBase> confirmed) {
        return alone(admin, () -> {
            Spot feet = around.feet(admin).orElse(null);
            if (feet == null) {
                return done(End.NOT_ONLINE);
            }
            LaunchBase base = beside(admin).orElse(null);
            if (base == null) {
                return done(End.NO_BASE);
            }
            return site.read(base.world(), BasePlan.room(base)).thenCompose(read -> {
                if (read.isEmpty()) {
                    return done(End.FAILED);
                }
                Map<Cell, String> ours = ours(base);
                for (Cell cell : BasePlan.room(base)) {
                    String block = read.get().get(cell).block();
                    if (!block.isEmpty() && !block.equals(ours.get(cell))) {
                        return done(new BaseResult(End.CHANGED, block));
                    }
                }
                if (!confirmed.test(base)) {
                    return done(new BaseResult(End.ASK, base.id()));
                }
                LaunchBaseClaims now = claims;
                if (now == null) {
                    return done(End.FAILED);
                }
                LaunchBase removing = base.with(LaunchBase.State.REMOVING, base.claim());
                if (!store.keep(removing)) {
                    return done(End.FAILED);
                }
                return takeBack(removing, now).thenApply(gone -> BaseResult.of(gone ? End.REMOVED : End.FAILED));
            });
        });
    }

    /** Finishes what a crash or a failure left half done. A base in a world that is not open waits. */
    public CompletableFuture<Void> recover() {
        CompletableFuture<Void> all = CompletableFuture.completedFuture(null);
        if (!store.readable() || !busy.compareAndSet(false, true)) {
            return all;
        }
        return cleanUp().whenComplete((done, failed) -> busy.set(false));
    }

    private CompletableFuture<Void> cleanUp() {
        LaunchBaseClaims now = claims;
        if (now == null) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<Void> all = CompletableFuture.completedFuture(null);
        for (LaunchBase base : store.all()) {
            if (base.state() != LaunchBase.State.STANDING) {
                all = all.thenCompose(before -> takeBack(base, now).thenAccept(gone -> {}));
            }
        }
        return all;
    }

    /** Empties the cells that still hold our block, releases the claim and forgets the base. */
    private CompletableFuture<Boolean> takeBack(LaunchBase base, LaunchBaseClaims claims) {
        Map<Cell, String> ours = ours(base);
        List<BasePlan.Part> parts = BasePlan.parts(base);
        return site.read(base.world(), ours.keySet())
                .thenCompose(read -> {
                    if (read.isEmpty()) {
                        return CompletableFuture.completedFuture(false);
                    }
                    List<Cell> cells = parts.reversed().stream()
                            .filter(part -> !part.rest())
                            .map(BasePlan.Part::part)
                            .filter(cell ->
                                    ours.get(cell).equals(read.get().get(cell).block()))
                            .toList();
                    return site.empty(base.world(), cells);
                })
                .thenApply(emptied -> {
                    if (!emptied) {
                        return false;
                    }
                    Optional<String> claim = base.claim().or(() -> claims.find(base.claimName(), base.world()));
                    return claim.map(claims::release).orElse(true) && store.forget(base.id());
                })
                .exceptionally(failed -> false);
    }

    private CompletableFuture<BaseResult> alone(PlayerId admin, Supplier<CompletableFuture<BaseResult>> work) {
        if (!around.allowed(admin)) {
            return done(End.NOT_ALLOWED);
        }
        if (!store.readable()) {
            return done(End.UNREADABLE);
        }
        if (!busy.compareAndSet(false, true)) {
            return done(End.BUSY);
        }
        CompletableFuture<BaseResult> result;
        try {
            result = cleanUp().thenCompose(cleaned -> work.get());
        } catch (RuntimeException e) {
            result = CompletableFuture.failedFuture(e);
        }
        return result.exceptionally(failed -> BaseResult.of(End.FAILED))
                .whenComplete((ended, failed) -> busy.set(false));
    }

    private static Map<Cell, String> ours(LaunchBase base) {
        Map<Cell, String> ours = new java.util.LinkedHashMap<>();
        BasePlan.parts(base).forEach(part -> ours.put(part.part(), part.block()));
        return ours;
    }

    private static double distance(LaunchBase base, Spot spot) {
        return Math.hypot(base.centre().x() + 0.5 - spot.x(), base.centre().z() + 0.5 - spot.z());
    }

    private static CompletableFuture<BaseResult> done(End end) {
        return done(BaseResult.of(end));
    }

    private static CompletableFuture<BaseResult> done(BaseResult result) {
        return CompletableFuture.completedFuture(result);
    }
}
