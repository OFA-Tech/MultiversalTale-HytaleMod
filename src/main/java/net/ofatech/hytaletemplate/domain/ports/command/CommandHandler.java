package net.ofatech.hytaletemplate.domain.ports.command;

import net.ofatech.hytaletemplate.domain.result.Result;

@FunctionalInterface
public interface CommandHandler {

    Result<Reply> handle(CommandContext context);
}
