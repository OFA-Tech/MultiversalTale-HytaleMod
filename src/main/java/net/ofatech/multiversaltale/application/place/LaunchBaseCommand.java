package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Locale;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.command.ArgType;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.command.Reply;
import net.ofatech.multiversaltale.domain.result.Result;

/** {@code /launchbase place}, {@code remove} and {@code remove confirm}; the Places page does the same. */
@AutoService(ModCommand.class)
public final class LaunchBaseCommand implements ModCommand {

    private final LaunchBaseModule bases;

    public LaunchBaseCommand(LaunchBaseModule bases) {
        this.bases = bases;
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("launchbase")
                .description("Places or removes a launch base")
                .permission("launchbase")
                .optionalArg("action", ArgType.GREEDY_STRING, "place, remove, remove confirm")
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerId player = context.sender().player().orElseThrow().id();
        String action = context.arg("action")
                .map(String::valueOf)
                .orElse("")
                .strip()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
        switch (action) {
            case "place" -> bases.place(player);
            case "remove" -> bases.remove(player, false);
            case "remove confirm" -> bases.remove(player, true);
            default -> {
                return Result.success(Reply.of("/launchbase place | remove | remove confirm"));
            }
        }
        // What happened is said in the chat.
        return Result.success(Reply.of(bases.working(player)));
    }
}
