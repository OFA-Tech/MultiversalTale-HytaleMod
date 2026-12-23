package net.ofatech.hytaletemplate.application.placeholders;

import com.google.auto.service.AutoService;
import net.ofatech.hytaletemplate.application.component.FeatureModule;
import net.ofatech.hytaletemplate.application.component.ModuleContext;
import net.ofatech.hytaletemplate.domain.ports.capability.Placeholders;

@AutoService(FeatureModule.class)
public final class PlaceholdersModule implements FeatureModule {

    @Override
    public void start(ModuleContext context) {
        if (context.capabilities().find(Placeholders.class).isPresent()) {
            context.log().info("Placeholders are available: welcome and greeting texts are resolved");
        } else {
            context.log().info("No placeholder mod installed: texts are sent as written");
        }
    }
}
