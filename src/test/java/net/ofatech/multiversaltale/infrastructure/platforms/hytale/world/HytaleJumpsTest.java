package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What the adapter hands to Hytale; Hytale itself is only in the game. */
class HytaleJumpsTest {

    private static final String MOON = "multiversaltale_moon";

    private final Game game = new Game();
    private final RecordingLog log = new RecordingLog();
    private final HytaleJumps jumps = new HytaleJumps(game, log, Runnable::run);

    @BeforeEach
    void boot() {
        jumps.preload();
        game.movement.clear();
    }

    @Test
    void theWorldGetsTheThreeLandingSpeedsAndKeepsHytalesJump() {
        jumps.set(MOON, 2);

        JsonObject movement = json(game.movement.getLast());
        assertThat(movement.get("JumpForce").getAsDouble()).isCloseTo(11.8, within(1e-3));
        assertThat(movement.get("MinFallSpeedToEngageRoll").getAsDouble()).isCloseTo(42, within(1e-3));
        assertThat(movement.get("MaxFallSpeedRollFullMitigation").getAsDouble()).isCloseTo(50, within(1e-3));
        assertThat(movement.get("MaxFallSpeedToEngageRoll").getAsDouble()).isCloseTo(62, within(1e-3));
        String rules = game.worlds.get(MOON);
        assertThat(rules).startsWith("MT_Jumps_");
        assertThat(json(game.rules.get(rules))
                        .getAsJsonObject("Player")
                        .get("MovementConfig")
                        .getAsString())
                .isEqualTo(rules);
    }

    @Test
    void unchangedNumbersAreLoadedOnce() {
        jumps.set(MOON, 2);
        jumps.set(MOON, 2);

        assertThat(game.movement).hasSize(1);
        assertThat(game.news).containsExactly(true, false);
    }

    /** Hytale resets every player on the server when world rules are loaded, whichever they are. */
    @Test
    void aNewPlaceTakesNothingFromPlayersAnywhere() {
        jumps.set(MOON, 2);
        game.gifted.addAll(List.of("default", MOON));

        jumps.set("othermod_luna", 3);

        assertThat(game.gifted).containsExactlyInAnyOrder("default", MOON);
        assertThat(game.worlds.get("othermod_luna")).isNotEqualTo(game.worlds.get(MOON));
    }

    @Test
    void newNumbersTakeNothingFromThePlayersThere() {
        jumps.set(MOON, 2);
        game.gifted.add(MOON);

        jumps.set(MOON, 1);
        jumps.set(MOON, 2);
        jumps.set(MOON, 3);

        assertThat(game.gifted).containsExactly(MOON);
        assertThat(json(game.movement.getLast()).get("MinFallSpeedToEngageRoll").getAsDouble())
                .isCloseTo(63, within(1e-3));
    }

    @Test
    void rulesNoWorldUsesAreUsedAgain() {
        for (int i = 0; i < HytaleJumps.SPARES * 3; i++) {
            jumps.set(MOON, 2 + i);
        }

        assertThat(game.movement).hasSize(HytaleJumps.SPARES * 3);
        assertThat(log.lines).isEmpty();
    }

    @Test
    void withEveryRuleInUseAWorldKeepsItsOwnAndItIsSaidOnce() {
        for (int i = 0; i < HytaleJumps.SPARES + 2; i++) {
            jumps.set("world" + i, 2 + i);
        }

        assertThat(game.worlds).hasSize(HytaleJumps.SPARES);
        assertThat(log.lines).hasSize(1);
    }

    @Test
    void withoutOurPartOfSavingNoWorldIsGivenOurRules() {
        game.savesClean = false;

        jumps.set(MOON, 2);
        jumps.set(MOON, 2);

        assertThat(game.worlds).isEmpty();
        assertThat(game.movement).isEmpty();
        assertThat(log.lines).hasSize(1);
    }

    @Test
    void numbersHytaleRefusesAreNotGivenToTheWorldAndAreTriedAgain() {
        game.loads = false;
        jumps.set(MOON, 2);
        assertThat(game.worlds).isEmpty();
        assertThat(log.lines).isNotEmpty();

        game.loads = true;
        jumps.set(MOON, 2);
        assertThat(game.worlds).containsKey(MOON);
    }

    @Test
    void aWorldThatKeepsFailingIsLoggedOnceUntilItWorksAgain() {
        game.closing = true;
        jumps.set(MOON, 2);
        jumps.set(MOON, 2);
        assertThat(log.lines).hasSize(1);

        game.closing = false;
        jumps.set(MOON, 2);
        jumps.set(MOON, 2);
        assertThat(game.news).containsExactly(true, true, true, false);

        game.closing = true;
        jumps.set(MOON, 2);
        assertThat(log.lines).hasSize(2);
    }

    /** A world thread holds Hytale's asset lock while it runs, and loading there would wait for itself. */
    @Test
    void nothingIsLoadedOnTheCallersThread() {
        List<Runnable> waiting = new ArrayList<>();
        HytaleJumps later = new HytaleJumps(game, log, waiting::add);
        later.preload();
        game.movement.clear();
        later.set(MOON, 2);
        assertThat(game.movement).isEmpty();

        waiting.forEach(Runnable::run);
        assertThat(game.movement).hasSize(1);
    }

    /** A world that still names one of our rules from before must find it, with Hytale's numbers. */
    @Test
    void theRulesASavedWorldNamesAreThereBeforeItIsRead() {
        assertThat(game.rules).hasSize(HytaleJumps.SPARES).containsKeys("MT_Jumps_1", "MT_Jumps_" + HytaleJumps.SPARES);
        assertThat(game.worlds).isEmpty();
    }

    /** The jump is a factor on each player, and a jump without its landing speeds would hurt. */
    @Test
    void aWorldsJumpCountsOnlyOnceTheWorldHasItsRules() {
        assertThat(jumps.scale(MOON)).isEqualTo(1);

        jumps.set(MOON, 2);
        assertThat(jumps.scale(MOON)).isEqualTo(2);

        jumps.release();
        assertThat(jumps.scale(MOON)).isEqualTo(1);
    }

    @Test
    void aWorldSomebodyElseGaveRulesKeepsItsOwnJump() {
        jumps.set(MOON, 2);

        game.foreign.add(MOON);

        assertThat(jumps.scale(MOON)).isEqualTo(1);
    }

    @Test
    void aWorldThatGetsNoRulesHasNoJumpOfItsOwn() {
        game.savesClean = false;

        jumps.set(MOON, 2);

        assertThat(jumps.scale(MOON)).isEqualTo(1);
    }

    /** Hytale does not load a saved world that names rules it does not know, so ours must not stay in the save. */
    @Test
    void noWorldIsLeftNamingOurRules() {
        jumps.set("test_mars", 2);
        jumps.set(MOON, 3);

        jumps.release();

        assertThat(game.left).containsExactlyInAnyOrder("test_mars", MOON);
        game.news.clear();
        jumps.set(MOON, 4);
        assertThat(game.news).isEmpty();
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

    /** Resets players as Hytale does when a file is loaded. */
    private static final class Game implements HytaleJumps.Game {

        private final List<String> movement = new ArrayList<>();
        private final Map<String, String> rules = new HashMap<>();
        private final Map<String, String> worlds = new HashMap<>();
        /** Worlds whose players have a speed or a flight that another mod gave. */
        private final Set<String> gifted = new HashSet<>();

        private final Set<String> foreign = new HashSet<>();

        private final List<Boolean> news = new ArrayList<>();
        private final List<String> left = new ArrayList<>();
        private boolean loads = true;
        private boolean savesClean = true;
        private boolean closing;

        @Override
        public HytaleJumps.Numbers normal() {
            return new HytaleJumps.Numbers("Default", 11.8, 21, 25, 31);
        }

        @Override
        public boolean savesClean() {
            return savesClean;
        }

        @Override
        public boolean loadMovement(String id, String parent, String json) {
            gifted.removeIf(world -> id.equals(worlds.get(world)));
            movement.add(json);
            return loads;
        }

        @Override
        public boolean loadRules(String id, String json) {
            gifted.clear();
            rules.put(id, json);
            return loads;
        }

        @Override
        public boolean foreign(String world) {
            return foreign.contains(world);
        }

        @Override
        public boolean inUse(String id) {
            return worlds.containsValue(id);
        }

        @Override
        public void leave(String world) {
            left.add(world);
        }

        @Override
        public void use(String world, String id, boolean changed, Runnable told, Consumer<Throwable> failed) {
            news.add(changed);
            if (closing) {
                failed.accept(new IllegalStateException("closing"));
                return;
            }
            worlds.put(world, id);
            told.run();
        }
    }
}
