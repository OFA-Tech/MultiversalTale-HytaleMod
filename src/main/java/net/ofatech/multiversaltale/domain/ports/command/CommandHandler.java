package net.ofatech.multiversaltale.domain.ports.command;

import net.ofatech.multiversaltale.domain.result.Result;

@FunctionalInterface
public interface CommandHandler {

    Result<Reply> handle(CommandContext context);
}
