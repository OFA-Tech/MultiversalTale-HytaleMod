package net.ofatech.hytaletemplate.fakes;

import net.ofatech.hytaletemplate.domain.model.ModSettings;
import net.ofatech.hytaletemplate.domain.ports.config.SettingsProvider;

public final class FakeSettings implements SettingsProvider {

    public ModSettings settings = ModSettings.DEFAULTS;

    @Override
    public ModSettings current() {
        return settings;
    }
}
