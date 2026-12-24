package net.ofatech.multiversaltale.infrastructure.platforms.hytale.command;

import com.hypixel.hytale.server.core.command.system.CommandRegistry;
import net.ofatech.multiversaltale.domain.ports.command.CommandHandler;
import net.ofatech.multiversaltale.domain.ports.command.CommandRegistrar;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.system.Log;

public final class HytaleCommandRegistrar implements CommandRegistrar {

    private final CommandRegistry registry;
    private final String basePermission;
    private final Log log;

    public HytaleCommandRegistrar(CommandRegistry registry, String basePermission, Log log) {
        this.registry = registry;
        this.basePermission = basePermission;
        this.log = log;
    }

    @Override
    public void register(CommandSpec spec, CommandHandler handler) {
        registry.registerCommand(new SpecCommand(spec, handler, basePermission, log));
    }
}
