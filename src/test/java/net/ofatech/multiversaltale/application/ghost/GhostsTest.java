package net.ofatech.multiversaltale.application.ghost;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.Claims;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Death;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Ghost;
import net.ofatech.multiversaltale.fakes.FakePlayerKeep;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class GhostsTest {

    private static final Spot DIED = new Spot("moon", 0, 100, 0);

    private final PlayerId player = new PlayerId(UUID.randomUUID());
    private final FakePlayerKeep keep = new FakePlayerKeep();
    private Ghosts.Rules rules = new Ghosts.Rules(true, 32, 10);
    private boolean claimed;
    private boolean refusedByAMod;
    private final java.util.List<PlayerId> asked = new java.util.ArrayList<>();
    private final java.util.Set<UUID> creatures = new java.util.HashSet<>();
    private final List<PlayerId> left = new ArrayList<>();
    private final RecordingLog log = new RecordingLog();
    private final Ghosts ghosts = new Ghosts(
            () -> rules,
            (who, spot) -> !claimed,
            keep,
            left::add,
            creatures::contains,
            who -> {
                asked.add(who);
                return refusedByAMod;
            },
            death -> Optional.empty(),
            log);

    @Test
    void aSaveThatThrowsAsAGhostEndsStopsNeitherTheRespawnNorTheNews() {
        die();
        keep.failing = true;

        assertThatCode(() -> assertThat(ghosts.end(player)).isTrue()).doesNotThrowAnyException();

        assertThat(left).containsExactly(player);
        assertThat(log.contains("cannot save")).isTrue();
    }

    private static final class Body implements Ghost {
        final PlayerId player;
        Spot at = DIED;
        boolean revived;
        /** Left the game before the respawn. */
        boolean gone;

        Body(PlayerId player) {
            this.player = player;
        }

        @Override
        public PlayerId player() {
            return player;
        }

        @Override
        public Spot at() {
            return at;
        }

        @Override
        public void moveTo(Spot spot) {
            at = spot;
        }

        @Override
        public void revive(Runnable out) {
            revived = true;
            if (!gone) {
                out.run();
            }
        }
    }

    private boolean die() {
        Death death = new Death(player, DIED, false, null);
        boolean may = ghosts.mayBecome(death);
        if (may) {
            ghosts.became(death);
        }
        return may;
    }

    @Test
    void noGhostStartsWhereOnlySomebodysTrustWouldLetThemIn() {
        Claims friendsLand = new Claims() {
            @Override
            public boolean mayUse(PlayerId who, Spot spot) {
                return true;
            }

            @Override
            public boolean mayUseWithoutTrust(PlayerId who, Spot spot) {
                return false;
            }
        };
        Ghosts there = new Ghosts(
                () -> rules,
                friendsLand,
                keep,
                left::add,
                creatures::contains,
                who -> false,
                death -> Optional.empty(),
                log);

        assertThat(there.mayBecome(new Death(player, DIED, false, null))).isFalse();
    }

    @Test
    void aDeathWhoseModeWasNeverEnteredLeavesNoGhost() {
        assertThat(ghosts.mayBecome(new Death(player, DIED, false, null))).isTrue();
        assertThat(ghosts.isGhost(player)).isFalse();
        assertThat(keep.kept).isEmpty();
        assertThat(left).isEmpty();
    }

    @Test
    void anotherModCanRefuseAGhostAndIsAskedOnlyWhenThereWouldBeOne() {
        claimed = true;
        die();
        assertThat(asked).isEmpty();

        claimed = false;
        refusedByAMod = true;
        assertThat(die()).isFalse();
        assertThat(asked).containsExactly(player);
        assertThat(ghosts.isGhost(player)).isFalse();
        assertThat(keep.kept).isEmpty();
    }

    @Test
    void whoIsKilledByAPlayersCreatureDoesNotBecomeOne() {
        UUID wolf = UUID.randomUUID();
        creatures.add(wolf);
        assertThat(ghosts.mayBecome(new Death(player, DIED, false, wolf))).isFalse();
        assertThat(ghosts.mayBecome(new Death(player, DIED, false, UUID.randomUUID())))
                .isTrue();
    }

    @Test
    void aGhostEndedFromAnotherThreadDuringItsTurnStaysEnded() throws Exception {
        Thread[] other = {null};
        boolean[] end = {false};
        Ghosts[] one = {null};
        one[0] = new Ghosts(
                () -> rules,
                (who, spot) -> {
                    // Asked in the middle of a turn: somebody else ends the ghost right now.
                    if (end[0]) {
                        end[0] = false;
                        other[0] = new Thread(() -> one[0].end(player));
                        other[0].start();
                        try {
                            other[0].join(200);
                        } catch (InterruptedException e) {
                            throw new AssertionError(e);
                        }
                    }
                    return true;
                },
                keep,
                left::add,
                creatures::contains,
                who -> false,
                death -> Optional.empty(),
                log);
        one[0].became(new Death(player, DIED, false, null));

        end[0] = true;
        one[0].turn(new Body(player));
        other[0].join(10_000);

        assertThat(one[0].isGhost(player)).isFalse();
        assertThat(keep.kept).isEmpty();
        assertThat(left).containsExactly(player);
    }

    @Test
    void whoLeavesBeforeTheRespawnStaysAGhost() {
        die();
        rules = new Ghosts.Rules(false, 32, 10);
        Body body = new Body(player);
        body.gone = true;

        ghosts.turn(body);

        assertThat(body.revived).isTrue();
        assertThat(ghosts.isGhost(player)).isTrue();
        assertThat(keep.kept).isNotEmpty();
        assertThat(left).isEmpty();
    }

    @Test
    void neitherOtherModsNorTheClaimsAreAskedWhileOtherThreadsAreHeld() {
        List<String> held = new ArrayList<>();
        Ghosts[] one = {null};
        PlayerId other = new PlayerId(UUID.randomUUID());
        // What a listener that waits for a world thread does, while that thread is in here for somebody else.
        Runnable waits = () -> {
            Thread thread = new Thread(() -> one[0].end(other));
            thread.start();
            try {
                thread.join(5_000);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            if (thread.isAlive()) {
                held.add("held");
            }
        };
        one[0] = new Ghosts(
                () -> rules,
                (who, spot) -> {
                    waits.run();
                    return true;
                },
                keep,
                who -> {
                    left.add(who);
                    waits.run();
                },
                creatures::contains,
                who -> false,
                death -> Optional.empty(),
                log);
        one[0].became(new Death(player, DIED, false, null));

        one[0].turn(new Body(player));
        rules = new Ghosts.Rules(false, 32, 10);
        one[0].turn(new Body(player));

        assertThat(left).containsExactly(player);
        assertThat(held).isEmpty();
    }

    @Test
    void nobodyIsAGhostWhileTheSwitchIsOff() {
        rules = new Ghosts.Rules(false, 32, 10);
        assertThat(die()).isFalse();
        assertThat(ghosts.isGhost(player)).isFalse();
    }

    @Test
    void whoDiesBecomesAGhost() {
        assertThat(die()).isTrue();
        assertThat(ghosts.isGhost(player)).isTrue();
    }

    @Test
    void aDeathARealmTakesIsNeverAGhostAndTheRealmIsRemembered() {
        Claims anyLand = (who, spot) -> true;
        Ghosts there = new Ghosts(
                () -> rules,
                anyLand,
                keep,
                left::add,
                creatures::contains,
                who -> false,
                death -> Optional.of("test:land"),
                log);
        Death death = new Death(player, DIED, false, null);
        assertThat(there.mayBecome(death)).isFalse();
        assertThat(there.isGhost(player)).isFalse();
        assertThat(there.deathRealm(player)).isEqualTo(Optional.of("test:land"));
        there.clearDeathRealm(player);
        assertThat(there.deathRealm(player)).isEmpty();
    }

    @Test
    void aRealmTakingEveryDeathLeavesNoGhostEvenWhileTheGhostSwitchIsOn() {
        Ghosts there = new Ghosts(
                () -> rules,
                (who, spot) -> true,
                keep,
                left::add,
                creatures::contains,
                who -> false,
                death -> Optional.of("test:land"),
                log);
        Death death = new Death(player, DIED, false, null);
        assertThat(there.mayBecome(death)).isFalse();
        assertThat(there.isGhost(player)).isFalse();
        assertThat(there.deathRealm(player)).isEqualTo(Optional.of("test:land"));
    }

    @Test
    void aRealmTakesADespiteTheGhostSwitchBeingOff() {
        rules = new Ghosts.Rules(false, 32, 10);
        Claims anyLand = (who, spot) -> true;
        Ghosts there = new Ghosts(
                () -> rules,
                anyLand,
                keep,
                left::add,
                creatures::contains,
                who -> false,
                death -> Optional.of("test:land"),
                log);
        Death death = new Death(player, DIED, false, null);
        assertThat(there.mayBecome(death)).isFalse();
        assertThat(there.isGhost(player)).isFalse();
        assertThat(there.deathRealm(player)).isEqualTo(Optional.of("test:land"));
    }

    @Test
    void aRealmTakesADeathKilledByAPlayer() {
        Claims anyLand = (who, spot) -> true;
        Ghosts there = new Ghosts(
                () -> rules,
                anyLand,
                keep,
                left::add,
                creatures::contains,
                who -> false,
                death -> Optional.of("test:land"),
                log);
        Death pvp = new Death(player, DIED, true, null);
        assertThat(there.mayBecome(pvp)).isFalse();
        assertThat(there.isGhost(player)).isFalse();
        assertThat(there.deathRealm(player)).isEqualTo(Optional.of("test:land"));
    }

    @Test
    void aRealmTakesADiesOnClaimedLandTheyMayNotUse() {
        Claims claimedLand = (who, spot) -> false;
        Ghosts there = new Ghosts(
                () -> rules,
                claimedLand,
                keep,
                left::add,
                creatures::contains,
                who -> false,
                death -> Optional.of("test:land"),
                log);
        Death death = new Death(player, DIED, false, null);
        assertThat(there.mayBecome(death)).isFalse();
        assertThat(there.isGhost(player)).isFalse();
        assertThat(there.deathRealm(player)).isEqualTo(Optional.of("test:land"));
    }

    @Test
    void aRealmTakesADiesRefusedByAnotherMod() {
        refusedByAMod = true;
        Claims anyLand = (who, spot) -> true;
        Ghosts there = new Ghosts(
                () -> rules,
                anyLand,
                keep,
                left::add,
                creatures::contains,
                who -> {
                    asked.add(who);
                    return refusedByAMod;
                },
                death -> Optional.of("test:land"),
                log);
        Death death = new Death(player, DIED, false, null);
        assertThat(there.mayBecome(death)).isFalse();
        assertThat(there.isGhost(player)).isFalse();
        assertThat(there.deathRealm(player)).isEqualTo(Optional.of("test:land"));
    }

    @Test
    void whoIsKilledByAPlayerDoesNot() {
        assertThat(ghosts.mayBecome(new Death(player, DIED, true, null))).isFalse();
    }

    @Test
    void whoDiesOnLandTheyMayNotUseDoesNot() {
        claimed = true;
        assertThat(die()).isFalse();
    }

    @Test
    void aGhostThatEndsIsToldOnce() {
        ghosts.end(player);
        assertThat(left).isEmpty();
        die();
        ghosts.end(player);
        ghosts.end(player);
        assertThat(left).containsExactly(player);
    }

    @Test
    void aGhostStaysWithinTheRange() {
        die();
        Body body = new Body(player);
        body.at = new Spot("moon", 31, 100, 0);
        ghosts.turn(body);
        assertThat(body.at.x()).isEqualTo(31);
        body.at = new Spot("moon", 33, 100, 0);
        ghosts.turn(body);
        assertThat(body.at.x()).isEqualTo(31);
    }

    @Test
    void aGhostIsMovedOutOfLandItMayNotUse() {
        die();
        Body body = new Body(player);
        claimed = true;
        body.at = new Spot("moon", 5, 100, 0);
        ghosts.turn(body);
        assertThat(body.at).isEqualTo(DIED);
    }

    @Test
    void theTimeLimitBringsItBack() {
        rules = new Ghosts.Rules(true, 32, 1);
        die();
        Body body = new Body(player);
        for (int second = 0; second < 59; second++) {
            ghosts.turn(body);
        }
        assertThat(body.revived).isFalse();
        ghosts.turn(body);
        assertThat(body.revived).isTrue();
        assertThat(ghosts.isGhost(player)).isFalse();
        assertThat(keep.kept).isEmpty();
    }

    @Test
    void noLimitMeansNone() {
        rules = new Ghosts.Rules(true, 32, 0);
        die();
        Body body = new Body(player);
        for (int second = 0; second < 3600; second++) {
            ghosts.turn(body);
        }
        assertThat(body.revived).isFalse();
    }

    @Test
    void switchingOffBringsItBack() {
        die();
        rules = new Ghosts.Rules(false, 32, 10);
        Body body = new Body(player);
        ghosts.turn(body);
        assertThat(body.revived).isTrue();
    }

    @Test
    void anotherWorldEndsIt() {
        die();
        Body body = new Body(player);
        body.at = new Spot("earth", 0, 100, 0);
        ghosts.turn(body);
        assertThat(body.revived).isTrue();
    }

    @Test
    void aRestartKeepsTheGhostItsPlaceAndTheTimeLeft() {
        rules = new Ghosts.Rules(true, 32, 1);
        die();
        Body body = new Body(player);
        for (int second = 0; second < 40; second++) {
            ghosts.turn(body);
        }
        Ghosts after = new Ghosts(
                () -> rules,
                (who, spot) -> true,
                keep,
                left::add,
                creatures::contains,
                who -> false,
                death -> Optional.empty(),
                log);
        assertThat(after.isGhost(player)).isTrue();
        Body again = new Body(player);
        again.at = new Spot("moon", 40, 100, 0);
        after.turn(again);
        assertThat(again.at).isEqualTo(DIED);
        for (int second = 0; second < 19; second++) {
            after.turn(again);
        }
        assertThat(again.revived).isTrue();
    }
}
