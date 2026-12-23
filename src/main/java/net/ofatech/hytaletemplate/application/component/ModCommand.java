package net.ofatech.hytaletemplate.application.component;

import net.ofatech.hytaletemplate.domain.ports.command.CommandContext;
import net.ofatech.hytaletemplate.domain.ports.command.CommandSpec;
import net.ofatech.hytaletemplate.domain.ports.command.Reply;
import net.ofatech.hytaletemplate.domain.result.Result;

/** A chat command. Annotate implementations with {@code @AutoService(ModCommand.class)}. */
public interface ModCommand {

    CommandSpec spec();

    Result<Reply> execute(CommandContext context);
}
