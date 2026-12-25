package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Course;
import net.ofatech.multiversaltale.domain.model.space.Drift;
import net.ofatech.multiversaltale.domain.model.space.Pull;
import net.ofatech.multiversaltale.domain.model.space.WayBack;
import net.ofatech.multiversaltale.domain.ports.game.Floating;
import net.ofatech.multiversaltale.domain.ports.game.FloatingBody;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;

/** Players keep their speed where a place lets nothing fall. */
@AutoService(FeatureModule.class)
public final class DriftModule implements FeatureModule {

    private final Places places;
    private final Floating floating;

    /** The speed only, over a restart; the course is checked anew from where they stand. */
    private final Kept<Vec> speeds = new Kept<>(
            "drift",
            Vec.ZERO,
            speed -> speed.equals(Vec.ZERO) ? Map.of() : Map.of("x", speed.x(), "y", speed.y(), "z", speed.z()),
            found -> new Vec(found.getOrDefault("x", 0.0), found.getOrDefault("y", 0.0), found.getOrDefault("z", 0.0)));

    private Subscription leaving = () -> {};

    /** Kept while a player is offline, so logging out does not stop them. */
    private final Map<PlayerId, Flight> flights = new ConcurrentHashMap<>();

    /** Where players in a floating place last stood. */
    private final Map<PlayerId, Spot> footholds = new ConcurrentHashMap<>();

    private final OpenBodies open;

    public DriftModule(Places places, Floating floating, OpenBodies open) {
        this.open = open;
        this.places = places;
        this.floating = floating;
    }

    void keepIn(PlayerKeep store) {
        speeds.store(store);
    }

    @Override
    public void setup(ModuleContext context) {
        floating.everyTick(this::turn);
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlayerKeep.class).ifPresent(this::keepIn);
        leaving = context.events()
                .subscribe(
                        PlayerLeft.class, event -> speeds.write(event.player().id()));
    }

    @Override
    public void shutdown() {
        leaving.close();
    }

    void saveKept() {
        speeds.save();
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
            boolean flew = flights.remove(body.player()) != null;
            if (flew) {
                body.stop();
            }
            // Not on canFloat alone: a player who just rejoined may not float yet, and keeps their speed.
            if (flew || !space) {
                speeds.put(body.player(), Vec.ZERO);
            }
            return;
        }
        Vec position = vec(feet);
        Flight before = flights.get(body.player());
        Course now = before == null
                ? new Course(
                        speeds.get(body.player()).equals(Vec.ZERO) ? body.ownSpeed() : speeds.get(body.player()),
                        position)
                : before.course().after(position, seconds);
        now = now.withSpeed(body.withHits(now.speed()), position);
        // Asked once a second, as the design says.
        boolean stale = before == null || !before.at().world().equals(feet.world()) || before.age() + seconds >= 1;
        List<Pull> pulls = stale ? open.in(body.player(), feet.world()) : before.pulls();
        now = now.pulled(Pull.total(pulls, position).times(seconds));
        flights.put(body.player(), new Flight(now, feet, pulls, stale ? 0 : before.age() + seconds));
        body.move(now.speed());
        speeds.put(body.player(), now.speed());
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

    List<Pull> pulls(PlayerId player) {
        Flight flight = flights.get(player);
        return flight == null ? List.of() : flight.pulls();
    }

    /** The name of the planet or moon between a floating player and their way back. */
    Optional<String> inTheWay(PlayerId player) {
        Flight flight = flights.get(player);
        return flight == null
                ? Optional.empty()
                : home(player)
                        .flatMap(home -> WayBack.inTheWay(vec(flight.at()), home, flight.pulls()))
                        .flatMap(pull -> open.name(flight.at().world(), pull.centre()));
    }

    /** Takes effect on the next tick. */
    void steer(PlayerId player, Vec speed) {
        flights.computeIfPresent(
                player,
                (id, flight) -> new Flight(
                        flight.course().withSpeed(speed, vec(flight.at())), flight.at(), flight.pulls(), flight.age()));
    }

    private static Vec vec(Spot spot) {
        return new Vec(spot.x(), spot.y(), spot.z());
    }

    /** @param age seconds since the pulls were asked for */
    private record Flight(Course course, Spot at, List<Pull> pulls, double age) {}
}
