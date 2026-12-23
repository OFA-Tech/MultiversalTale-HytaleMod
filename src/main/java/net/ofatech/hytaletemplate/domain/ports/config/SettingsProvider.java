package net.ofatech.hytaletemplate.domain.ports.config;

import net.ofatech.hytaletemplate.domain.model.ModSettings;

public interface SettingsProvider {

    ModSettings current();
}
