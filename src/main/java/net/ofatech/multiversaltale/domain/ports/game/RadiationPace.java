package net.ofatech.multiversaltale.domain.ports.game;

/** ScienceCore's pace, which admins can change: ask each time it is shown. */
public interface RadiationPace {

    /** What a real rate in mSv per day brings into the dose bar, in mSv per hour played. */
    double barRate(double millisievertPerDay);
}
