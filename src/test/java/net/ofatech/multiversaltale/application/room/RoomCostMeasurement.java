package net.ofatech.multiversaltale.application.room;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Box;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Room;
import net.ofatech.multiversaltale.domain.model.room.RoomState;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import net.ofatech.multiversaltale.fakes.TestPlaces;
import net.ofatech.multiversaltale.infrastructure.system.OwnThreadWorkers;

/**
 * What a world's rooms cost per tick. Not a test: run {@code gradlew measureRooms -Pstrict}. Blocks are worked out in
 * memory, so reading them from Hytale is not in the numbers.
 */
public final class RoomCostMeasurement {

    private static final Duration TICK = Duration.ofNanos(33_333_333);
    private static final int TICKS_PER_SECOND = 30;
    private static long tickStarted = System.nanoTime();

    public static void main(String[] args) {
        for (int warmUp = 0; warmUp < 10; warmUp++) {
            measure(10, 16, false, 1, false);
            measure(10, 16, true, 1, false);
            measure(2, 32, warmUp % 2 == 0, 1, false);
        }
        load("before");
        for (boolean partial : new boolean[] {false, true}) {
            fullSlice(partial);
        }
        sorting(16 * 16 * 16);
        sorting(32 * 32 * 32);
        System.out.println(
                "rooms | side | blocks | what happens | busy ticks | average ms | 99% ms | worst ms | worst ms without a collection");
        for (int side : new int[] {16, 32}) {
            for (boolean partial : new boolean[] {false, true}) {
                for (int rooms : new int[] {1, 10, 50}) {
                    measure(rooms, side, partial, 1, true);
                }
            }
        }
        System.out.println("many small rooms");
        for (boolean partial : new boolean[] {false, true}) {
            for (int rooms : new int[] {100, 500}) {
                measure(rooms, 5, partial, 1, true);
            }
        }
        System.out.println("many machines, 5 to a room (the rooms column counts machines)");
        for (boolean partial : new boolean[] {false, true}) {
            for (int machines : new int[] {50, 250}) {
                measure(machines, 16, partial, 5, true);
            }
        }
        load("after");
    }

    /** The whole machine's processor use, so that a busy PC shows in the report. */
    private static void load(String when) {
        var system = ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean.class);
        system.getCpuLoad();
        LockSupport.parkNanos(1_000_000_000L);
        System.out.printf(
                "PC load %s: %.0f%% of %d processors%n",
                when, system.getCpuLoad() * 100, system.getAvailableProcessors());
    }

    /** The block limit without the time limit: what 2,000 blocks of one search cost. */
    private static void fullSlice(boolean partial) {
        Blocks blocks = new Blocks(32, partial, 1);
        long[] nanos = new long[200];
        for (int round = 0; round < nanos.length; round++) {
            AirSearch search = new AirSearch(blocks, blocks.machine(0), 32 * 32 * 32, 64);
            // The first call also sets the search up.
            search.run(64);
            long before = System.nanoTime();
            if (search.run(2000) != 2000) {
                throw new IllegalStateException("the search ended early");
            }
            nanos[round] = System.nanoTime() - before;
        }
        Arrays.sort(nanos);
        System.out.printf(
                "2000 blocks, %s: %.3f ms median, %.3f ms 99%%%n",
                partial ? "30% partial" : "empty", nanos[100] / 1e6, nanos[198] / 1e6);
    }

    /** The end of a search: the room sorts its blocks, all in that one tick. */
    private static void sorting(int size) {
        int[] entries = new Random(1).ints(size).toArray();
        long[] nanos = new long[200];
        for (int round = 0; round < nanos.length; round++) {
            long before = System.nanoTime();
            new Room(new Cell(0, 0, 0), entries);
            nanos[round] = System.nanoTime() - before;
        }
        Arrays.sort(nanos);
        System.out.printf("sorting a room of %d blocks: %.3f ms (median)%n", size, nanos[nanos.length / 2] / 1e6);
    }

    private static void measure(int count, int side, boolean partial, int perRoom, boolean print) {
        Blocks blocks = new Blocks(side, partial, perRoom);
        FakeClock clock = new FakeClock();
        FakePlaceSettings settings = new FakePlaceSettings();
        settings.roomSize = side * side * side;
        Rooms rooms = new Rooms(
                TestPlaces.all(), () -> clock.now.plusNanos(System.nanoTime() - tickStarted), new OwnThreadWorkers());
        rooms.start(settings, new RecordingLog());
        for (int room = 0; room < count; room++) {
            rooms.load(TestPlaces.MOON, blocks.machine(room), SavedRoom.NEW, false);
            rooms.playerAt(PlayerId.of(new UUID(0, room)), blocks.inside(room));
        }
        // Long enough for every search, the last room's included.
        // On a slow tick a search gets as little as 64 blocks.
        int searching = count * (side * side * side / 64 + 2) + 2 * TICKS_PER_SECOND;

        report(count, side, partial, "first search", run(rooms, clock, blocks, searching), print);
        full(rooms, count, blocks);
        report(count, side, partial, "nothing changes", run(rooms, clock, blocks, 60 * TICKS_PER_SECOND), print);
        blocks.version++;
        report(count, side, partial, "every room changes", run(rooms, clock, blocks, searching), print);
        full(rooms, count, blocks);
    }

    /** A measurement of rooms that never closed would measure the wrong thing. */
    private static void full(Rooms rooms, int count, Blocks blocks) {
        for (int room = 0; room < count; room++) {
            var status = rooms.status(TestPlaces.MOON, blocks.machine(room)).orElseThrow();
            if (status.state() != RoomState.FILLING && status.state() != RoomState.FULL) {
                throw new IllegalStateException("room " + room + " is " + status);
            }
        }
    }

    private static long[] run(Rooms rooms, FakeClock clock, Blocks blocks, int ticks) {
        // The second half: the same times, with the ticks a garbage collection ran in set to zero.
        long[] nanos = new long[2 * ticks];
        for (int tick = 0; tick < ticks; tick++) {
            clock.now = clock.now.plus(TICK);
            long collected = collections();
            long before = System.nanoTime();
            tickStarted = before;
            rooms.tick(TestPlaces.MOON, blocks);
            nanos[tick] = System.nanoTime() - before;
            // The last ticks take real time, so that the last rooms get sorted.
            if (tick >= ticks - TICKS_PER_SECOND) {
                LockSupport.parkNanos(2_000_000);
            }
            nanos[ticks + tick] = collections() == collected ? nanos[tick] : 0;
        }
        return nanos;
    }

    private static long collections() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(GarbageCollectorMXBean::getCollectionCount)
                .sum();
    }

    private static void report(int count, int side, boolean partial, String what, long[] both, boolean print) {
        if (!print) {
            return;
        }
        long[] nanos = Arrays.copyOf(both, both.length / 2);
        long quiet = Arrays.stream(both, nanos.length, both.length).max().orElse(0);
        // Ticks that only walk the list are under 50 µs; they would hide what a working tick costs.
        long[] busy =
                Arrays.stream(nanos).filter(time -> time > 50_000).sorted().toArray();
        long[] shown = busy.length == 0 ? Arrays.stream(nanos).sorted().toArray() : busy;
        System.out.printf(
                "%5d | %4d | %6s | %s | %d of %d | %.3f | %.3f | %.3f | %.3f%n",
                count,
                side,
                partial ? "30% partial" : "empty",
                what,
                busy.length,
                nanos.length,
                Arrays.stream(shown).average().orElse(0) / 1e6,
                shown[(int) (shown.length * 0.99)] / 1e6,
                shown[shown.length - 1] / 1e6,
                quiet / 1e6);
    }

    /** Cubes of this side in a row, full walls around each. */
    private static final class Blocks implements AirBlocks {
        private static final BlockShape SLAB = BlockShape.of(List.of(new Box(0, 0, 0, 1, 0.5, 1)));

        private final int side;
        private final int pitch;
        private final boolean partial;
        private final int perRoom;
        private int version = 1;

        private Blocks(int side, boolean partial, int perRoom) {
            this.perRoom = perRoom;
            this.side = side;
            this.pitch = side + 4;
            this.partial = partial;
        }

        Cell machine(int room) {
            return new Cell(room / perRoom * pitch + room % perRoom, 100, 0);
        }

        Spot inside(int room) {
            return new Spot(TestPlaces.MOON, room / perRoom * pitch + 1.5, 101.5, 1.5);
        }

        @Override
        public int rules() {
            return 1;
        }

        @Override
        public int changes(Area area) {
            return version;
        }

        @Override
        public BlockShape shape(Cell cell) {
            int x = Math.floorMod(cell.x(), pitch);
            int y = cell.y() - 100;
            int z = cell.z();
            if (x >= side || y < 0 || y >= side || z < 0 || z >= side) {
                return BlockShape.FULL;
            }
            return partial && Math.floorMod(x * 31 + y * 17 + z * 7, 10) < 3 ? SLAB : BlockShape.EMPTY;
        }

        @Override
        public boolean openToSky(Cell cell) {
            return false;
        }
    }
}
