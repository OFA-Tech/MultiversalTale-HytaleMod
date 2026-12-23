package net.ofatech.hytaletemplate.domain.ports.command;

public interface CommandRegistrar {

    void register(CommandSpec spec, CommandHandler handler);
}
