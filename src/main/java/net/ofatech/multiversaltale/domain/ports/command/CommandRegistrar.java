package net.ofatech.multiversaltale.domain.ports.command;

public interface CommandRegistrar {

    void register(CommandSpec spec, CommandHandler handler);
}
