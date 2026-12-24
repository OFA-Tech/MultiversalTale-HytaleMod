package net.ofatech.multiversaltale.domain.model.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SafeSpotTest {

    private final Set<String> stone = new HashSet<>();
    private final Set<String> water = new HashSet<>();
    private final SafeSpot.Blocks blocks = new SafeSpot.Blocks() {
        @Override
        public boolean free(int x, int y, int z) {
            return !solid(x, y, z) && !water.contains(at(x, y, z));
        }

        @Override
        public boolean solid(int x, int y, int z) {
            return stone.contains(at(x, y, z));
        }
    };

    @Test
    void aGoodSpotIsKeptExactly() {
        floor(63);

        assertThat(SafeSpot.onGround(blocks, spot(1.3, 64, 2.8))).contains(spot(1.3, 64, 2.8));
        assertThat(SafeSpot.onGround(blocks, spot(1.3, 65.5, 2.8))).contains(spot(1.3, 65.5, 2.8));
    }

    @Test
    void findsTheGroundFarBelow() {
        floor(99);

        assertThat(SafeSpot.onGround(blocks, spot(0, 140, 0))).contains(spot(0.5, 100, 0.5));
    }

    @Test
    void aSpotBesideIsBetterThanTheRoof() {
        floor(63);
        for (int y = 64; y < 80; y++) {
            stone.add(at(0, y, 0));
        }

        Spot found = SafeSpot.onGround(blocks, spot(0.5, 64, 0.5)).orElseThrow();

        assertThat(found.y()).isEqualTo(64);
        assertThat(Math.max(Math.abs(found.x() - 0.5), Math.abs(found.z() - 0.5)))
                .isEqualTo(1);
    }

    @Test
    void needsTwoFreeBlocksAndDryGround() {
        floor(63);
        floor(65);

        assertThat(SafeSpot.onGround(blocks, spot(0, 64, 0))).contains(spot(0.5, 66, 0.5));

        layer(water, 66);
        assertThat(SafeSpot.onGround(blocks, spot(0, 64, 0))).isEmpty();
    }

    @Test
    void withoutGroundThereIsNoSpot() {
        assertThat(SafeSpot.onGround(blocks, spot(0, 64, 0))).isEmpty();
    }

    @Test
    void belowZeroToo() {
        stone.add(at(-1, -11, -1));

        assertThat(SafeSpot.onGround(blocks, spot(-0.3, -10, -0.3))).contains(spot(-0.3, -10, -0.3));
    }

    @Test
    void floatingNeedsOnlyRoom() {
        assertThat(SafeSpot.floating(blocks, spot(0, 1, 0))).contains(spot(0, 1, 0));

        stone.add(at(0, 2, 0));
        assertThat(SafeSpot.floating(blocks, spot(0, 1, 0))).contains(spot(0.5, 3, 0.5));

        for (int y = 0; y < 100; y++) {
            stone.add(at(0, y, 0));
        }
        assertThat(SafeSpot.floating(blocks, spot(0, 1, 0))).isEmpty();
    }

    private void floor(int y) {
        layer(stone, y);
    }

    private static void layer(Set<String> kind, int y) {
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                kind.add(at(x, y, z));
            }
        }
    }

    private static String at(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    private static Spot spot(double x, double y, double z) {
        return new Spot("world", x, y, z);
    }
}
