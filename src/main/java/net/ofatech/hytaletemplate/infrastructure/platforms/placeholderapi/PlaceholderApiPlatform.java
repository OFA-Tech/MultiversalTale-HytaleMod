package net.ofatech.hytaletemplate.infrastructure.platforms.placeholderapi;

import com.google.auto.service.AutoService;
import net.ofatech.hytaletemplate.domain.ports.platform.CapabilityBinder;
import net.ofatech.hytaletemplate.domain.ports.platform.ModPlatform;

/** PlaceholderAPI (HelpChat). Safe to load without the mod: PlaceholderAPI classes are only reached in bind. */
@AutoService(ModPlatform.class)
public final class PlaceholderApiPlatform implements ModPlatform {

    @Override
    public String modId() {
        return "HelpChat:PlaceholderAPI";
    }

    @Override
    public void bind(CapabilityBinder binder) {
        PlaceholderApiBridge.bind(binder);
    }
}
