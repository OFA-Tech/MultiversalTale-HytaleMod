package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Course;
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
    private final Map<PlayerId, Course> courses = new ConcurrentHashMap<>();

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
        boolean floats = places.in(feet.world()).filter(PlaceSheet::floating).isPresent() && body.canFloat();
        if (!floats) {
            if (courses.remove(body.player()) != null) {
                body.stop();
            }
            return;
        }
        Vec position = new Vec(feet.x(), feet.y(), feet.z());
        Course before = courses.get(body.player());
        Course now = before == null ? new Course(body.ownSpeed(), position) : before.after(position, seconds);
        now = now.withSpeed(body.withHits(now.speed()), position);
        courses.put(body.player(), now);
        body.move(now.speed());
    }
}
