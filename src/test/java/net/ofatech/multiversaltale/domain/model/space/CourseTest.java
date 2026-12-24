package net.ofatech.multiversaltale.domain.model.space;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import net.ofatech.multiversaltale.domain.model.place.Vec;
import org.junit.jupiter.api.Test;

class CourseTest {

    private static final double TICK = 1 / 30.0;

    @Test
    void aFreePlayerKeepsTheirSpeed() {
        Course course = fly(new Course(new Vec(4, 0, 0), Vec.ZERO), new Vec(4, 0, 0), 60);

        assertThat(course.speed()).isEqualTo(new Vec(4, 0, 0));
    }

    @Test
    void aWallStopsThePlayerWithinASecond() {
        Course course = fly(new Course(new Vec(4, 0, 0), Vec.ZERO), Vec.ZERO, 1.1);

        assertThat(course.speed().length()).isCloseTo(0, within(1e-6));
    }

    @Test
    void aSlowConnectionDoesNotCostSpeed() {
        Course course = fly(new Course(new Vec(4, 0, 0), Vec.ZERO), new Vec(2.5, 0, 0), 10);

        assertThat(course.speed()).isEqualTo(new Vec(4, 0, 0));
    }

    @Test
    void aNewSpeedGetsAWholeSecondToShow() {
        Course still = fly(new Course(Vec.ZERO, Vec.ZERO), Vec.ZERO, 0.9);

        Course pushed = fly(still.withSpeed(new Vec(0, 5, 0), Vec.ZERO), Vec.ZERO, 0.5);

        assertThat(pushed.speed()).isEqualTo(new Vec(0, 5, 0));
    }

    /** @param real how the player really moves, whatever the course says */
    private static Course fly(Course course, Vec real, double seconds) {
        Course now = course;
        for (int tick = 1; tick <= Math.round(seconds / TICK); tick++) {
            now = now.after(real.times(tick * TICK), TICK);
        }
        return now;
    }
}
