package net.ofatech.multiversaltale.application.room;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;
import net.ofatech.multiversaltale.fakes.FakeClock;
import net.ofatech.multiversaltale.fakes.FakePlaceSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BlockRulesTest {

    private final FakeClock clock = new FakeClock();
    private final FakePlaceSettings settings = new FakePlaceSettings();
    private final Map<String, List<Tightness>> answers = new HashMap<>();
    private final BlockRules rules = new BlockRules(clock);
    private int questions;

    @BeforeEach
    void start() {
        rules.start(settings, new AirServices() {
            @Override
            public List<Tightness> holdsAir(String block) {
                questions++;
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
        assertThat(rules.of("Open_State", "Wood_Oak_Fence")).isEqualTo(Tightness.NO);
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

        assertThat(rules.of("Hatch_Closed", "Hatch")).isEqualTo(Tightness.YES);
        assertThat(rules.of("Hatch_Open", "Hatch")).isEqualTo(Tightness.BY_SHAPE);
    }

    @Test
    void anAnswerIsKeptAndLookedAtAgainAfterTenSeconds() {
        rules.version();
        of("Field");
        of("Field");
        assertThat(questions).isEqualTo(1);
        int before = rules.version();

        answers.put("Field", List.of(Tightness.YES));
        clock.now = clock.now.plusSeconds(9);
        assertThat(rules.version()).isEqualTo(before);
        clock.now = clock.now.plusSeconds(1);

        assertThat(rules.version()).isNotEqualTo(before);
        assertThat(of("Field")).isEqualTo(Tightness.YES);
    }

    @Test
    void theVersionStaysWhileNothingChanges() {
        of("Field");
        int before = rules.version();

        clock.now = clock.now.plusSeconds(60);

        assertThat(rules.version()).isEqualTo(before);
    }

    @Test
    void anAdminsListCountsWhileTheServerRuns() {
        assertThat(of("My_Net")).isEqualTo(Tightness.BY_SHAPE);
        settings.leakyBlocks = List.of("My_Net");
        clock.now = clock.now.plusSeconds(10);
        rules.version();

        assertThat(of("My_Net")).isEqualTo(Tightness.NO);
    }

    private Tightness of(String block) {
        return rules.of(block, block);
    }
}
