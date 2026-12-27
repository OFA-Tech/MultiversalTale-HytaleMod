package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import com.google.auto.service.AutoService;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;

/** Registers the MultiversalTale pages with ControlCore's Guide once the platforms are bound. */
@AutoService(FeatureModule.class)
public final class GuideModule implements FeatureModule {

    public GuideModule() {}

    @Override
    public void setup(ModuleContext context) {
        // ControlCore is a required dependency, so it is set up in production; find() keeps tests that
        // run the runtime without ControlCore from failing.
        ControlCoreApi.find().ifPresent(api -> ControlCoreGuide.connect(api.guide(), context.log()));
    }
}
