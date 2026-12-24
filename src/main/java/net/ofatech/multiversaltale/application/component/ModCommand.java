package net.ofatech.multiversaltale.application.component;

import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.command.Reply;
import net.ofatech.multiversaltale.domain.result.Result;

/** A chat command. Annotate implementations with {@code @AutoService(ModCommand.class)}. */
public interface ModCommand {

    CommandSpec spec();

    Result<Reply> execute(CommandContext context);
}
