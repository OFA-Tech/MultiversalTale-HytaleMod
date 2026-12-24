package net.ofatech.multiversaltale.application.component;

import net.ofatech.multiversaltale.api.MultiversalTaleEvents;
import net.ofatech.multiversaltale.domain.ports.command.CommandRegistrar;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** What a {@link FeatureModule} receives in its lifecycle hooks. */
public record ModuleContext(
        Capabilities capabilities,
        CommandRegistrar commands,
        MultiversalTaleEvents events,
        Scheduler scheduler,
        Log log) {}
