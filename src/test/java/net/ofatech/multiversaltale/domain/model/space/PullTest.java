package net.ofatech.multiversaltale.domain.model.space;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Body;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PullTest {

    private static final Vec CENTRE = new Vec(100, 50, -20);
    private static final Pull MOON = new Pull(CENTRE, 64, 1.62);

    @ParameterizedTest
    @CsvSource({"64, 1.62", "128, 0.405", "256, 0.10125", "512, 0.0253125", "512.1, 0", "5000, 0"})
    void getsWeakerWithTheSquareOfTheDistanceAndEnds(double distance, double expected) {
        Vec pull = MOON.at(CENTRE.plus(new Vec(distance, 0, 0)));

        assertThat(pull.length()).isCloseTo(expected, within(1e-9));
        assertThat(pull.x()).isLessThanOrEqualTo(0);
    }

    @Test
    void theExactCentreDoesNotPull() {
        assertThat(MOON.at(CENTRE)).isEqualTo(Vec.ZERO);
    }

    @Test
    void insideTheBodyThePullFallsInAStraightLineToNothingAtTheCentre() {
        assertThat(MOON.at(CENTRE.plus(new Vec(32, 0, 0))).length()).isCloseTo(0.81, within(1e-9));
        assertThat(MOON.at(CENTRE.plus(new Vec(16, 0, 0))).length()).isCloseTo(0.405, within(1e-9));
    }

    @Test
    void neverPullsHarderThanAtTheSurface() {
        assertThat(MOON.at(CENTRE.plus(new Vec(0, 1, 0))).length()).isLessThan(1.62);
    }

    @Test
    void twoBodiesPullTogether() {
        List<Pull> pair = List.of(new Pull(new Vec(-100, 0, 0), 64, 1.62), new Pull(new Vec(100, 0, 0), 64, 1.62));

        assertThat(Pull.total(pair, Vec.ZERO).length()).isCloseTo(0, within(1e-9));
        assertThat(Pull.total(pair, new Vec(20, 0, 0)).x()).isPositive();
    }

    @Test
    void onlyABodyThatIsOpenToThePlayerPulls() {
        List<Body> bodies = List.of(new Body("test:open", CENTRE, 64), new Body("test:closed", Vec.ZERO, 64));

        List<Pull> pulls = Pull.of(
                bodies,
                id -> Optional.ofNullable(Map.of("test:open", known(1.62)).get(id)));

        assertThat(pulls).containsExactly(MOON);
    }

    @Test
    void anOpenBodyWithUnknownGravityIsThereButDoesNotPull() {
        List<Pull> pulls =
                Pull.of(List.of(new Body("test:rock", CENTRE, 64)), id -> Optional.of(new Fact.Unknown<>("?")));

        assertThat(pulls).containsExactly(new Pull(CENTRE, 64, 0));
    }

    private static Fact<Double> known(double value) {
        return new Fact.Known<>(value, "", Optional.empty());
    }
}
