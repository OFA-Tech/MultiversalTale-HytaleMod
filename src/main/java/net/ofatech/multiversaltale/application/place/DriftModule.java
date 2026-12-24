package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Course;
import net.ofatech.multiversaltale.domain.model.space.Drift;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.FloatingBody;

/** Players keep their speed where a place lets nothing fall. */
@AutoService(FeatureModule.class)
public final class DriftModule implements FeatureModule {

    private final Places places;
    private final Floating floating;

    /**
     * Kept while a player is offline, so logging out does not stop them.
     * shortcut: a restart empties it, save it once ControlCore 0.23 is required.
     */
    private final Map<PlayerId, Flight> flights = new ConcurrentHashMap<>();

    /** Where players in a floating place last stood. */
    private final Map<PlayerId, Spot> footholds = new ConcurrentHashMap<>();

    public DriftModule(Places places, Floating floating) {
        this.places = places;
        this.floating = floating;
    }

    @Override
    public void setup(ModuleContext context) {
        floating.everyTick(this::turn);
    }

    private void turn(FloatingBody body, double seconds) {
        Spot feet = body.feet();
        boolean space = places.in(feet.world()).filter(PlaceSheet::floating).isPresent();
        if (!space) {
            footholds.remove(body.player());
        } else if (body.standing()) {
            footholds.put(body.player(), feet);
        }
        if (!space || !body.canFloat()) {
            if (flights.remove(body.player()) != null) {
                body.stop();
            }
            return;
        }
        Vec position = vec(feet);
        Flight before = flights.get(body.player());
        Course now = before == null
                ? new Course(body.ownSpeed(), position)
                : before.course().after(position, seconds);
        now = now.withSpeed(body.withHits(now.speed()), position);
        flights.put(body.player(), new Flight(now, feet));
        body.move(now.speed());
    }

    /** Empty while the player is not floating. */
    Optional<Drift> drift(PlayerId player) {
        return Optional.ofNullable(flights.get(player))
                .map(flight -> new Drift(vec(flight.at()), flight.course().speed()));
    }

    /** Where a floating player last stood in this world. */
    Optional<Vec> home(PlayerId player) {
        Flight flight = flights.get(player);
        return Optional.ofNullable(footholds.get(player))
                .filter(foothold ->
                        flight != null && foothold.world().equals(flight.at().world()))
                .map(DriftModule::vec);
    }

    /** Takes effect on the next tick. */
    void steer(PlayerId player, Vec speed) {
        flights.computeIfPresent(
                player, (id, flight) -> new Flight(flight.course().withSpeed(speed, vec(flight.at())), flight.at()));
    }

    private static Vec vec(Spot spot) {
        return new Vec(spot.x(), spot.y(), spot.z());
    }

    private record Flight(Course course, Spot at) {}
}
