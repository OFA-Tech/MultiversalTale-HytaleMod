package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Breathing;

/** Players cannot breathe where a place has no air, while an admin has that danger switched on. */
@AutoService(FeatureModule.class)
public final class AirModule implements FeatureModule {

    private final PlaceAir air;
    private final Breathing breathing;
    private volatile PlaceSettings settings;
    private Subscription changes = () -> {};

    public AirModule(PlaceAir air, Breathing breathing) {
        this.air = air;
        this.breathing = breathing;
    }

    @Override
    public void setup(ModuleContext context) {
        breathing.stopWhere(this::takesBreath);
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> {
            settings = found;
            changes = found.onDangerChange(breathing::askAgain);
        });
    }

    @Override
    public void shutdown() {
        changes.close();
        settings = null;
    }

    private boolean takesBreath(Breathing.Breather breather) {
        PlaceSettings now = settings;
        return now != null
                && now.speed(Danger.AIR) > 0
                && breather.suit().cover(Danger.AIR) <= 0
                && air.around(breather.player(), breather.spot()).air() == Air.NOT_BREATHABLE;
    }
}
