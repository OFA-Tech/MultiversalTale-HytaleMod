package net.ofatech.multiversaltale.application.place;

import java.util.Optional;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Surroundings;
import net.ofatech.multiversaltale.domain.model.room.RoomAir;
import net.ofatech.sciencecore.domain.science.Unit;

/** The one answer to "what surrounds this player's head?": a room that holds air first, then the place. */
public final class PlaceAir {

    private static final Surroundings ROOM = new Surroundings(
            new Fact.Known<>(
                    Unit.ATMOSPHERE.toSi(1), "Rooms hold the same air as an ordinary world.", Optional.empty(), true),
            Air.BREATHABLE);
    private static final Surroundings UNKNOWN =
            new Surroundings(new Fact.Unknown<>("Nothing is known about this spot."), Air.UNKNOWN);

    private final Places places;
    private final Rooms rooms;
    private final Arrivals arrivals;

    public PlaceAir(Places places, Rooms rooms, Arrivals arrivals) {
        this.places = places;
        this.rooms = rooms;
        this.arrivals = arrivals;
    }

    /** Whether a suit can take in air here. Worlds that are not a place of ours are ordinary ones, with air. */
    public boolean fillsSuits(PlayerId player, Spot spot) {
        return places.in(spot.world()).isEmpty() || around(player, spot).air() == Air.BREATHABLE;
    }

    /** Whether a room keeps out a danger that rooms stop. While that is not known yet, it does. */
    boolean keptOut(PlayerId player, Spot spot) {
        boolean justArrived = arrivals.justArrived(player, spot.world()) || arrivals.waitingAtBed(player, spot.world());
        RoomAir room = rooms.around(spot);
        if (room == RoomAir.FULL) {
            return true;
        }
        return (justArrived || room == RoomAir.UNSURE)
                && places.in(spot.world())
                        .filter(place -> Air.of(place.pressure(), place.air()) != Air.BREATHABLE)
                        .isPresent();
    }

    /** Unknown in worlds that are not a place of ours, and while a room may be here that was not searched yet. */
    public Surroundings around(PlayerId player, Spot spot) {
        boolean justArrived = arrivals.justArrived(player, spot.world());
        Optional<PlaceSheet> place = places.in(spot.world());
        if (place.isEmpty()) {
            return UNKNOWN;
        }
        if (arrivals.waitingAtBed(player, spot.world())) {
            return UNKNOWN;
        }
        RoomAir room = rooms.around(spot);
        if (room == RoomAir.FULL) {
            return ROOM;
        }
        Fact<Double> pressure = place.get().pressure();
        Air air = Air.of(pressure, place.get().air());
        boolean unsure = justArrived || room == RoomAir.UNSURE;
        return unsure && air != Air.BREATHABLE ? UNKNOWN : new Surroundings(pressure, air);
    }
}
