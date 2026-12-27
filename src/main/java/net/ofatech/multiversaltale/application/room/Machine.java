package net.ofatech.multiversaltale.application.room;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Room;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.domain.model.room.RoomState;
import net.ofatech.multiversaltale.domain.model.room.RoomStatus;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.room.Side;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;

/** One machine, the last closed room it found, and the times that are running for it. */
public final class Machine {

    /** How far a room may go. */
    record Limits(int size, int reach) {}

    /** How long filling a closed room takes. */
    public static final Duration FILLING = Duration.ofSeconds(10);
    /** How long the air stays after a break is found, before it is gone unless the room is closed again. */
    public static final Duration LEAKING = Duration.ofSeconds(10);

    private static final Duration SWITCHED_OFF = Duration.ofMinutes(5);
    private static final Duration DOUBT = Duration.ofSeconds(30);
    private static final Duration LONGEST_WAIT = Duration.ofSeconds(10);
    private static final Duration BETWEEN_CHECKS = Duration.ofSeconds(1);
    private static final Duration BETWEEN_SEARCHES = Duration.ofSeconds(1);
    private static final Duration BETWEEN_SEARCHES_WITHOUT_A_ROOM = Duration.ofSeconds(5);

    /** The most blocks a search is made for. */
    private static final int MOST = 32_768;

    final Cell cell;

    private final boolean runByMod;
    private boolean powered;
    /** What the other mod said last, or 0 as long as it said nothing. */
    private int modSize;

    private Instant nextAsk = Instant.MIN;

    /** The switch. */
    private boolean on;
    /** Switched on, and powered if it needs that. */
    private boolean runs;

    private boolean air;
    private boolean broken;
    private boolean unloaded;

    /** The last closed one. Kept while it leaks or is switched off. */
    private Room room;

    /** The last search that ended, which knows whether anything has changed since. */
    private AirSearch last;

    private Limits searchedWith;

    private Instant fullAt;
    private Instant leakEnds;
    private Instant offEnds;
    private Instant brokenEnds;

    /** Until then a room that was saved with air counts as unsure. */
    private Instant doubtEnds;

    private Instant nextCheck;
    private Instant queuedSince;
    /** Empty until the first search after loading. */
    private Instant searchedAt;

    /** The time of a leak is over, and the next search result says whether the air is gone. */
    private boolean deciding;

    private RoomState toldState = RoomState.SEARCHING;
    private SavedRoom toldSaved;

    /** @param runByMod whether another mod says if it runs and how much it can fill */
    Machine(Cell cell, SavedRoom saved, boolean runByMod, Instant now) {
        this.cell = cell;
        this.runByMod = runByMod;
        powered = !runByMod;
        toldSaved = saved;
        on = saved.on();
        runs = on && powered;
        air = saved.air() && saved.airEnds().map(now::isBefore).orElse(true);
        if (air) {
            doubtEnds = now.plus(DOUBT);
            leakEnds = on ? saved.airEnds().orElse(null) : null;
            offEnds = runs ? null : saved.airEnds().orElse(now.plus(SWITCHED_OFF));
        }
        queuedSince = now;
        nextCheck = now.plusMillis(Math.floorMod(cell.hashCode(), BETWEEN_CHECKS.toMillis()));
    }

    void loadAgain(Instant now) {
        unloaded = false;
        searchedAt = null;
        queuedSince = now;
    }

    void unload() {
        unloaded = true;
    }

    void breakDown(Instant now) {
        broken = true;
        brokenEnds = now.plus(LEAKING);
    }

    void switchTo(boolean on, Instant now) {
        this.on = on;
        startOrStop(now);
    }

    /** Whether to ask the mod that runs this machine, which is once a second. */
    boolean asks(Instant now) {
        if (!runByMod || broken || unloaded || now.isBefore(nextAsk)) {
            return false;
        }
        nextAsk = now.plus(BETWEEN_CHECKS);
        return true;
    }

    void answered(int answer, Instant now) {
        powered = answer > 0;
        if (powered) {
            modSize = Math.min(answer, MOST);
        }
        startOrStop(now);
    }

    private void startOrStop(Instant now) {
        boolean before = runs;
        runs = on && powered;
        if (runs == before) {
            return;
        }
        fullAt = null;
        offEnds = !runs && air ? now.plus(SWITCHED_OFF) : null;
        if (runs && !air) {
            last = null;
            loadAgain(now);
        }
    }

    boolean broken() {
        return broken;
    }

    boolean unloaded() {
        return unloaded;
    }

    /** Nothing is left that anyone could ask about. */
    boolean over() {
        return (broken || unloaded) && !air;
    }

    boolean searches() {
        return !broken && !unloaded && (runs || air);
    }

    /**
     * Lets time pass.
     *
     * @param running the search that is going on for this machine, or null
     * @return whether that search is out of date and must start again
     */
    boolean pass(Instant now, AirSearch running, Limits limits) {
        if (passed(fullAt, now)) {
            air = true;
            fullAt = null;
        }
        if (passed(offEnds, now) || passed(brokenEnds, now)) {
            empty();
        }
        if (!searches()) {
            if (passed(leakEnds, now)) {
                empty();
            }
            return false;
        }
        if (passed(leakEnds, now) && !deciding) {
            return decide(now, running, limits);
        }
        if (leakEnds != null || !now.isBefore(nextCheck)) {
            nextCheck = now.plus(BETWEEN_CHECKS);
            if (running == null && queuedSince == null && changed(limits)) {
                queuedSince = now;
            }
        }
        return false;
    }

    /** Only changes up to this moment count, so a door that keeps moving does not hold the air. */
    private boolean decide(Instant now, AirSearch running, Limits limits) {
        boolean outOfDate = running == null ? queuedSince != null || changed(limits) : running.changed();
        if (outOfDate) {
            queuedSince = now;
        }
        if (outOfDate || running != null) {
            deciding = true;
        } else {
            empty();
        }
        return outOfDate && running != null;
    }

    /** True once, when a room that was saved with air could not be searched for too long. */
    boolean doubtIsOver(Instant now) {
        if (!passed(doubtEnds, now)) {
            return false;
        }
        doubtEnds = null;
        return air && room == null;
    }

    boolean due(Instant now) {
        if (queuedSince == null || !searches()) {
            return false;
        }
        Duration pause = air || last == null || last.end().equals(Optional.of(AirSearch.End.CLOSED))
                ? BETWEEN_SEARCHES
                : BETWEEN_SEARCHES_WITHOUT_A_ROOM;
        return deciding || searchedAt == null || !now.isBefore(searchedAt.plus(pause));
    }

    Instant queuedSince() {
        return queuedSince;
    }

    /** Its search was for nothing, so it waits its turn again. */
    void again(Instant now) {
        queuedSince = now;
    }

    /** Lower goes first. One that waited too long goes before all, so busy rooms cannot hold it off for ever. */
    int priority(Stream<Cell> heads, Instant now) {
        if (now.isAfter(queuedSince.plus(LONGEST_WAIT))) {
            return -1;
        }
        if (leakEnds != null) {
            return 0;
        }
        if (searchedAt == null) {
            return 1;
        }
        return room != null && heads.anyMatch(room::has) ? 2 : 3;
    }

    AirSearch search(AirBlocks blocks, Limits limits, Instant now) {
        queuedSince = null;
        searchedAt = now;
        searchedWith = own(limits);
        return new AirSearch(blocks, cell, searchedWith.size(), searchedWith.reach());
    }

    /** @param sorted the room of a search that ended closed, otherwise null */
    void found(AirSearch search, Room sorted, Instant now) {
        last = search;
        AirSearch.End end = search.end().orElseThrow();
        if (end == AirSearch.End.CLOSED) {
            room = sorted;
            leakEnds = null;
            deciding = false;
            if (!air && fullAt == null) {
                fullAt = now.plus(FILLING);
            }
        } else if (deciding || !air || room == null && end != AirSearch.End.NOT_LOADED) {
            empty();
        } else if (end != AirSearch.End.NOT_LOADED && leakEnds == null) {
            leakEnds = now.plus(LEAKING);
        }
    }

    /** Whether the air of this room is at this head. */
    boolean holds(Spot head, Cell at, AirBlocks blocks) {
        if (!air || room == null || !room.has(at)) {
            return false;
        }
        // A block that changed may count its pockets in another way than the room does.
        if (leakEnds != null || blocks.changes(at.area()) == AirBlocks.NOT_LOADED) {
            return true;
        }
        int pocket = blocks.shape(at).pocketAt(head.x() - at.x(), head.y() - at.y(), head.z() - at.z());
        return pocket == BlockShape.SOLID || room.has(at, pocket) || last.changed();
    }

    boolean unsure(Cell at, int reach) {
        return air && room == null && doubtEnds != null && Room.distance(cell, at) <= reach;
    }

    boolean confirmedAt(Spot head, Cell at, AirBlocks blocks, Limits limits) {
        return air
                && runs
                && !unloaded
                && !broken
                && ends().isEmpty()
                && searchedAt != null
                && last != null
                && !changed(limits)
                && holds(head, at, blocks)
                && blocks.changes(at.area()) != AirBlocks.NOT_LOADED
                && blocks.shape(at).pocketAt(head.x() - at.x(), head.y() - at.y(), head.z() - at.z())
                        != BlockShape.SOLID;
    }

    /** Empty while the air is not running out. */
    Optional<Instant> ends() {
        return Stream.of(Optional.ofNullable(leakEnds), Optional.ofNullable(offEnds), Optional.ofNullable(brokenEnds))
                .flatMap(Optional::stream)
                .min(Instant::compareTo);
    }

    /** The cells of its closed room, each once, when it holds air; empty when it gives none; absent when not known. */
    Optional<Set<Cell>> cells() {
        if (unloaded || (runs && air && searchedAt == null)) {
            return Optional.empty();
        }
        RoomState state = state(true);
        return switch (state) {
            case SEARCHING, NOT_LOADED -> Optional.empty();
            case FULL -> ends().isEmpty() && room != null ? Optional.of(room.cells()) : Optional.of(Set.of());
            case FILLING, OPEN, TOO_BIG, LEAKING, SWITCHED_OFF -> Optional.of(Set.of());
            case NOT_NEEDED -> Optional.of(Set.of());
        };
    }

    RoomEnd ending(Instant end, Instant now) {
        return new RoomEnd(end.equals(leakEnds), seconds(end, now));
    }

    /** Whether the air around that machine stays when it stops. A machine can fill its own block, so its neighbors count. */
    boolean keepsAirAround(Machine other) {
        return air
                && room != null
                && ends().isEmpty()
                && Stream.of(Side.values())
                        .map(other.cell::next)
                        .anyMatch(next -> room.has(next) && (other.room == null || other.room.has(next)));
    }

    /** @param kept whether another machine keeps the air around this one */
    RoomStatus status(boolean needed, boolean kept, Limits limits, Instant now) {
        RoomState state = state(needed);
        Instant until = switch (state) {
            case FILLING -> fullAt;
            case LEAKING, SWITCHED_OFF -> ends().orElse(null);
            default -> null;
        };
        return new RoomStatus(
                state,
                until == null ? 0 : seconds(until, now),
                room == null ? 0 : room.size(),
                own(limits).size(),
                limits.reach(),
                last == null ? List.of() : last.way(),
                last != null && last.end().equals(Optional.of(AirSearch.End.OPEN)),
                on,
                kept);
    }

    /** Whether there is something to tell since the last time. */
    Optional<Told> tell(boolean needed) {
        RoomState state = state(needed);
        SavedRoom saved = new SavedRoom(on, air, air ? ends() : Optional.empty());
        if (state == toldState && saved.equals(toldSaved)) {
            return Optional.empty();
        }
        Told told = new Told(toldState, state, saved, toldSaved.air());
        toldState = state;
        toldSaved = saved;
        return Optional.of(told);
    }

    record Told(RoomState before, RoomState now, SavedRoom saved, boolean hadAir) {}

    private RoomState state(boolean needed) {
        if (unloaded) {
            return RoomState.NOT_LOADED;
        }
        if (!needed) {
            return RoomState.NOT_NEEDED;
        }
        if (leakEnds != null && last != null) {
            return RoomState.LEAKING;
        }
        if (!runs) {
            return RoomState.SWITCHED_OFF;
        }
        if (last == null) {
            return RoomState.SEARCHING;
        }
        return switch (last.end().orElseThrow()) {
            case CLOSED -> air ? RoomState.FULL : RoomState.FILLING;
            case OPEN -> RoomState.OPEN;
            case TOO_BIG -> RoomState.TOO_BIG;
            case NOT_LOADED -> RoomState.NOT_LOADED;
        };
    }

    private boolean changed(Limits limits) {
        return last != null && (last.changed() || !Objects.equals(own(limits), searchedWith));
    }

    private Limits own(Limits limits) {
        return modSize == 0 ? limits : new Limits(modSize, limits.reach());
    }

    private void empty() {
        air = false;
        room = null;
        fullAt = null;
        leakEnds = null;
        offEnds = null;
        doubtEnds = null;
        deciding = false;
    }

    private static boolean passed(Instant end, Instant now) {
        return end != null && !now.isBefore(end);
    }

    private static int seconds(Instant end, Instant now) {
        return (int) Math.max(0, Math.ceilDiv(Duration.between(now, end).toMillis(), 1000L));
    }
}
