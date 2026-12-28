package net.ofatech.multiversaltale.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.AbstractList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BlockRulesTest {

    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final Map<String, List<Tightness>> answers = new HashMap<>();
    private final BlockRules rules = new BlockRules(clock);
    private int questions;
    private Runnable whileAsked = () -> {};
    private boolean finishedElsewhere;

    @BeforeEach
    void start() {
        rules.start(settings, new AirServices() {
            @Override
            public List<Tightness> holdsAir(String block) {
                questions++;
                whileAsked.run();
                return answers.getOrDefault(block, List.of());
            }

            @Override
            public Optional<Integer> airLimit(String world, Cell machine) {
                return Optional.empty();
            }
        });
    }

    @Test
    void withoutOtherModsOurListAndTheShapeDecide() {
        settings.leakyBlocks = List.of("My_Net");

        assertThat(of("Rock_Stone")).isEqualTo(Tightness.BY_SHAPE);
        assertThat(of("Wood_Oak_Fence")).isEqualTo(Tightness.NO);
        assertThat(of("My_Net")).isEqualTo(Tightness.NO);
        assertThat(of("Open_State", "Wood_Oak_Fence")).isEqualTo(Tightness.NO);
    }

    @Test
    void anotherModCanSayYesOrNoToAnyBlock() {
        answers.put("Force_Field", List.of(Tightness.YES));
        answers.put("Wood_Oak_Fence", List.of(Tightness.YES));
        answers.put("Grate", List.of(Tightness.NO));

        assertThat(of("Force_Field")).isEqualTo(Tightness.YES);
        assertThat(of("Wood_Oak_Fence")).isEqualTo(Tightness.YES);
        assertThat(of("Grate")).isEqualTo(Tightness.NO);
    }

    @Test
    void oneNoIsEnoughAndByShapeLeavesItToUs() {
        answers.put("Field", List.of(Tightness.YES, Tightness.NO));
        answers.put("Glass", List.of(Tightness.BY_SHAPE, Tightness.YES));
        answers.put("Iron_Bars", List.of(Tightness.BY_SHAPE));

        assertThat(of("Field")).isEqualTo(Tightness.NO);
        assertThat(of("Glass")).isEqualTo(Tightness.YES);
        assertThat(of("Iron_Bars")).isEqualTo(Tightness.NO);
    }

    @Test
    void theModIsAskedAboutTheBlockAsItIsNow() {
        answers.put("Hatch_Closed", List.of(Tightness.YES));

        assertThat(of("Hatch_Closed", "Hatch")).isEqualTo(Tightness.YES);
        assertThat(of("Hatch_Open", "Hatch")).isEqualTo(Tightness.BY_SHAPE);
    }

    @Test
    void anAnswerIsKeptAndLookedAtAgainAfterTenSeconds() {
        rules.askOthers();
        of("Field");
        of("Field");
        assertThat(questions).isEqualTo(1);
        int before = rules.version();

        answers.put("Field", List.of(Tightness.YES));
        clock.now = clock.now.plusSeconds(9);
        rules.askOthers();
        assertThat(rules.version()).isEqualTo(before);
        clock.now = clock.now.plusSeconds(1);
        rules.askOthers();

        assertThat(rules.version()).isNotEqualTo(before);
        assertThat(of("Field")).isEqualTo(Tightness.YES);
    }

    @Test
    void theVersionStaysWhileNothingChanges() {
        of("Field");
        int before = rules.version();

        clock.now = clock.now.plusSeconds(60);
        rules.askOthers();

        assertThat(rules.version()).isEqualTo(before);
    }

    @Test
    void anAdminsListCountsWhileTheServerRuns() {
        assertThat(of("My_Net")).isEqualTo(Tightness.BY_SHAPE);
        settings.leakyBlocks = List.of("My_Net");
        clock.now = clock.now.plusSeconds(10);
        rules.askOthers();

        assertThat(of("My_Net")).isEqualTo(Tightness.NO);
    }

    @Test
    void theSavedLeakyBlocksListCountsThroughTheRealSettings() {
        AirServices others = new AirServices() {
            @Override
            public List<Tightness> holdsAir(String block) {
                return answers.getOrDefault(block, List.of());
            }

            @Override
            public Optional<Integer> airLimit(String world, Cell machine) {
                return Optional.empty();
            }
        };
        RealPlaceSettings leaking = new RealPlaceSettings();
        leaking.stored.put("multiversaltale:leaky-blocks", List.of("My_Net"));
        BlockRules strict = new BlockRules(clock);
        strict.start(leaking.settings, others);

        assertThat(strict.of("My_Net", "My_Net")).isEqualTo(Tightness.NO);

        RealPlaceSettings notLeaking = new RealPlaceSettings();
        BlockRules clean = new BlockRules(clock);
        clean.start(notLeaking.settings, others);

        assertThat(clean.of("My_Net", "My_Net")).isEqualTo(Tightness.BY_SHAPE);
    }

    @Test
    void untilOtherModsAreAskedOurListAndTheShapeDecide() {
        answers.put("Field", List.of(Tightness.YES));
        answers.put("Wood_Oak_Fence", List.of(Tightness.YES));
        assertThat(rules.askedAll()).isTrue();

        assertThat(rules.of("Field", "Field")).isEqualTo(Tightness.BY_SHAPE);
        assertThat(rules.of("Wood_Oak_Fence", "Wood_Oak_Fence")).isEqualTo(Tightness.NO);
        assertThat(questions).isZero();
        assertThat(rules.askedAll()).isFalse();
        int before = rules.version();

        rules.askOthers();

        assertThat(rules.askedAll()).isTrue();
        assertThat(rules.version()).isNotEqualTo(before);
        assertThat(rules.of("Field", "Field")).isEqualTo(Tightness.YES);
    }

    @Test
    void aBlockReadWhileAnotherWorldAsksIsStillAskedAbout() {
        answers.put("Field", List.of(Tightness.YES));
        // Our list is looked at in the middle of the first read, so this is another world asking right then.
        settings.leakyBlocks = new AbstractList<>() {
            @Override
            public String get(int index) {
                throw new IndexOutOfBoundsException(index);
            }

            @Override
            public int size() {
                rules.askOthers();
                return 0;
            }
        };

        rules.of("Field", "Field");
        rules.askOthers();

        assertThat(rules.of("Field", "Field")).isEqualTo(Tightness.YES);
    }

    @Test
    void anAnswerLikeOursChangesNothing() {
        rules.of("Rock", "Rock");
        int before = rules.version();

        rules.askOthers();

        assertThat(rules.version()).isEqualTo(before);
    }

    @Test
    void anotherWorldNeverWaitsForAModThatIsBeingAsked() {
        of("Field");
        clock.now = clock.now.plusSeconds(10);
        whileAsked = () -> elsewhere(() -> {
            rules.of("Field", "Field");
            rules.of("Never_Seen", "Never_Seen");
            rules.askOthers();
            return rules.version();
        });

        rules.askOthers();

        assertThat(finishedElsewhere).isTrue();
        assertThat(questions)
                .as("the other world leaves the asking to this one")
                .isEqualTo(2);
    }

    /** Runs this on another thread, as another world would, and waits for it like a mod with a lock of its own. */
    private void elsewhere(Callable<?> work) {
        whileAsked = () -> {};
        FutureTask<?> task = new FutureTask<>(work);
        Thread.ofVirtual().start(task);
        try {
            task.get(2, TimeUnit.SECONDS);
            finishedElsewhere = true;
        } catch (Exception e) {
            finishedElsewhere = false;
        }
    }

    private Tightness of(String block) {
        return of(block, block);
    }

    /** The answer once other mods were asked. */
    private Tightness of(String block, String base) {
        rules.of(block, base);
        rules.askOthers();
        return rules.of(block, base);
    }
}
