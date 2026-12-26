package net.ofatech.multiversaltale.application.place;

import java.time.Duration;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.fakes.FakeClock;

/** The air of places without rooms, for players who arrived long ago. */
final class SettledAir {

    private SettledAir() {}

    static PlaceAir of(Places places) {
        FakeClock clock = new FakeClock();
        return new PlaceAir(places, new Rooms(places, clock, Runnable::run), new Arrivals(clock, Duration.ZERO));
    }
}
