package net.ofatech.hytaletemplate.application.component;

import net.ofatech.hytaletemplate.api.TemplateEvents;
import net.ofatech.hytaletemplate.domain.ports.command.CommandRegistrar;
import net.ofatech.hytaletemplate.domain.ports.config.SettingsProvider;
import net.ofatech.hytaletemplate.domain.ports.game.Scheduler;
import net.ofatech.hytaletemplate.domain.ports.platform.Capabilities;
import net.ofatech.hytaletemplate.domain.ports.system.Log;

/** What a {@link FeatureModule} receives in its lifecycle hooks. */
public record ModuleContext(
        SettingsProvider settings,
        Capabilities capabilities,
        CommandRegistrar commands,
        TemplateEvents events,
        Scheduler scheduler,
        Log log) {}
