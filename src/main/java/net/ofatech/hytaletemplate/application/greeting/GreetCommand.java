package net.ofatech.hytaletemplate.application.greeting;

import com.google.auto.service.AutoService;
import net.ofatech.hytaletemplate.application.component.ModCommand;
import net.ofatech.hytaletemplate.domain.model.PlayerInfo;
import net.ofatech.hytaletemplate.domain.ports.command.ArgType;
import net.ofatech.hytaletemplate.domain.ports.command.CommandContext;
import net.ofatech.hytaletemplate.domain.ports.command.CommandSpec;
import net.ofatech.hytaletemplate.domain.ports.command.Reply;
import net.ofatech.hytaletemplate.domain.result.Result;

@AutoService(ModCommand.class)
public final class GreetCommand implements ModCommand {

    private final GreetingService greetings;

    public GreetCommand(GreetingService greetings) {
        this.greetings = greetings;
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("greet")
                .description("Say hello to another player")
                .arg("player", ArgType.STRING, "Name of the player to greet")
                .permission("greet")
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerInfo sender = context.sender().player().orElseThrow();
        return greetings
                .greet(sender, context.string("player"))
                .map(greeting -> Reply.of("You greeted " + greeting.target().name() + "."));
    }
}
