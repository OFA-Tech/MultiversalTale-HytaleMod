package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the adapter hands to Hytale; Hytale itself is only in the game. */
class HytaleJumpsTest {

    private static final String MOON = "multiversaltale_moon";

    private final Game game = new Game();
    private final RecordingLog log = new RecordingLog();
    private final HytaleJumps jumps = new HytaleJumps(game, log, Runnable::run);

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

    @Test
    void playersWhoCouldNotBeToldAreToldTheNextTime() {
        game.closing = true;
        jumps.set(MOON, 2);
        game.closing = false;
        jumps.set(MOON, 2);
        jumps.set(MOON, 2);

        assertThat(game.news).containsExactly(true, true, false);
        assertThat(game.movement).hasSize(1);
        assertThat(log.lines).isNotEmpty();
    }

    /** A world thread holds Hytale's asset lock while it runs, and loading there would wait for itself. */
    @Test
    void nothingIsLoadedOnTheCallersThread() {
        List<Runnable> waiting = new ArrayList<>();
        new HytaleJumps(game, log, waiting::add).set(MOON, 2);
        assertThat(game.movement).isEmpty();

        waiting.forEach(Runnable::run);
        assertThat(game.movement).hasSize(1);
    }

    @Test
    void theRulesASavedWorldNamesAreThereBeforeItIsRead() {
        jumps.preload(List.of(MOON));

        assertThat(json(game.movement.getLast()).get("JumpForce").getAsDouble()).isCloseTo(11.8, within(1e-3));
        assertThat(json(game.rules.getLast())
                        .getAsJsonObject("Player")
                        .get("MovementConfig")
                        .getAsString())
                .isEqualTo("MT_Jumps_" + MOON);
        assertThat(game.used).isEmpty();

        jumps.set(MOON, 2);
        assertThat(game.movement).hasSize(2);
        assertThat(game.news).containsExactly(true);
    }

    @Test
    void theWorldsWithOurFileAreTheOnesToPrepare(@TempDir Path worlds) throws IOException {
        Files.createDirectories(worlds.resolve("othermod_luna"));
        Files.writeString(worlds.resolve("othermod_luna").resolve(WorldOwners.FILE), "othermod:luna");
        Files.createDirectories(worlds.resolve("default"));

        assertThat(HytaleJumps.ours(worlds)).containsExactly("othermod_luna");
        assertThat(HytaleJumps.ours(worlds.resolve("none"))).isEmpty();
    }

    @Test
    void whatAnotherModMadeOfTheJumpStays() {
        assertThat(HytaleJumps.kept(11.8f, 11.8f, 23.6f)).isEqualTo(23.6f);
        assertThat(HytaleJumps.kept(5.9f, 11.8f, 23.6f)).isEqualTo(11.8f);
        assertThat(HytaleJumps.kept(0, 11.8f, 23.6f)).isZero();
        assertThat(HytaleJumps.kept(3, 0, 23.6f)).isEqualTo(23.6f);
    }

    /** Hytale does not load a saved world that names rules it does not know, so ours must not stay in the save. */
    @Test
    void noWorldIsLeftNamingOurRules() {
        jumps.preload(List.of("test_mars"));
        jumps.set(MOON, 2);

        jumps.release();

        assertThat(game.left).containsExactlyInAnyOrder("test_mars MT_Jumps_test_mars", MOON + " MT_Jumps_" + MOON);
        game.used.clear();
        jumps.set(MOON, 3);
        assertThat(game.used).isEmpty();
    }

    /** A server that is killed never runs our stop, so the file must say Hytale's rules all along. */
    @Test
    void aSaveNamesHytalesRulesAndTheWorldKeepsOurs() {
        String[] rules = {"MT_Jumps_test_mars"};

        String saved = HytaleJumps.savedWithHytales(() -> rules[0], name -> rules[0] = name, () -> rules[0]);

        assertThat(saved).isEqualTo("Default");
        assertThat(rules[0]).isEqualTo("MT_Jumps_test_mars");
        assertThatThrownBy(() -> HytaleJumps.savedWithHytales(() -> rules[0], name -> rules[0] = name, () -> {
                    throw new IllegalStateException("the disk is full");
                }))
                .hasMessage("the disk is full");
        assertThat(rules[0]).isEqualTo("MT_Jumps_test_mars");
    }

    @Test
    void rulesSomebodyElseGaveAreSavedAsTheyAre() {
        String[] rules = {"Creative_Hub"};

        String saved = HytaleJumps.savedWithHytales(() -> rules[0], name -> rules[0] = name, () -> rules[0]);

        assertThat(saved).isEqualTo("Creative_Hub");
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static final class Game implements HytaleJumps.Game {

        private final List<String> movement = new ArrayList<>();
        private final List<String> rules = new ArrayList<>();
        private final List<String> used = new ArrayList<>();
        private final List<Boolean> news = new ArrayList<>();
        private final List<String> left = new ArrayList<>();
        private boolean loads = true;
        private boolean closing;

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
        public void leave(String world, String id) {
            left.add(world + " " + id);
        }

        @Override
        public void use(String world, String id, boolean changed, Runnable told) {
            used.add(world + " " + id);
            news.add(changed);
            if (closing) {
                throw new IllegalStateException("closing");
            }
            told.run();
        }
    }
}
