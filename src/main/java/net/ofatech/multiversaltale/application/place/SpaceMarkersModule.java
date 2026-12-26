package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.ports.game.OpenSpaceMarkers;

/** Players find each other in open space on the map and the compass. */
@AutoService(FeatureModule.class)
public final class SpaceMarkersModule implements FeatureModule {

    private final SpaceAreas areas;
    private final OpenSpaceMarkers markers;

    public SpaceMarkersModule(SpaceAreas areas, OpenSpaceMarkers markers) {
        this.areas = areas;
        this.markers = markers;
    }

    @Override
    public void start(ModuleContext context) {
        markers.show(areas::elsewhere);
    }

    @Override
    public void shutdown() {
        markers.show((viewer, others) -> java.util.Map.of());
    }
}
