package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** What the adapter hands to Hytale; Hytale itself is only in the game. */
class HytaleJumpsTest {

    private static final String MOON = "multiversaltale_moon";

    private final Game game = new Game();
    private final RecordingLog log = new RecordingLog();
    private final HytaleJumps jumps = new HytaleJumps(game, log);

    @Test
    void theJumpAndAllThreeLandingSpeedsGoToTheGameTogether() {
        jumps.set(MOON, 2);

        JsonObject movement = json(game.movement.getLast());
        assertThat(movement.get("JumpForce").getAsDouble()).isCloseTo(23.6, within(1e-3));
        assertThat(movement.get("MinFallSpeedToEngageRoll").getAsDouble()).isCloseTo(42, within(1e-3));
        assertThat(movement.get("MaxFallSpeedRollFullMitigation").getAsDouble()).isCloseTo(50, within(1e-3));
        assertThat(movement.get("MaxFallSpeedToEngageRoll").getAsDouble()).isCloseTo(62, within(1e-3));
        assertThat(json(game.rules.getLast())
                        .getAsJsonObject("Player")
                        .get("MovementConfig")
                        .getAsString())
                .isEqualTo("MT_Jumps_" + MOON);
        assertThat(game.used).containsExactly(MOON + " MT_Jumps_" + MOON);
    }

    @Test
    void unchangedNumbersAreLoadedOnce() {
        jumps.set(MOON, 2);
        jumps.set(MOON, 2);
        assertThat(game.movement).hasSize(1);

        jumps.set(MOON, 1);
        assertThat(game.movement).hasSize(2);
        assertThat(json(game.movement.getLast()).get("JumpForce").getAsDouble()).isCloseTo(11.8, within(1e-3));
    }

    @Test
    void numbersHytaleRefusesAreNotGivenToTheWorldAndAreTriedAgain() {
        game.loads = false;
        jumps.set(MOON, 2);
        assertThat(game.used).isEmpty();
        assertThat(log.lines).isNotEmpty();

        game.loads = true;
        jumps.set(MOON, 2);
        assertThat(game.used).hasSize(1);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static final class Game implements HytaleJumps.Game {

        private final List<String> movement = new ArrayList<>();
        private final List<String> rules = new ArrayList<>();
        private final List<String> used = new ArrayList<>();
        private boolean loads = true;

        @Override
        public HytaleJumps.Numbers normal() {
            return new HytaleJumps.Numbers("Default", 11.8, 21, 25, 31);
        }

        @Override
        public boolean load(String id, String movementParent, String movementJson, String rulesJson) {
            movement.add(movementJson);
            rules.add(rulesJson);
            return loads;
        }

        @Override
        public void use(String world, String id, boolean changed) {
            used.add(world + " " + id);
        }
    }
}
