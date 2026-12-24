package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Locale;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.application.place.GiveUpModule.Answer;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.command.ArgType;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.command.Reply;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.result.Result;

/** What players can do while they are lost in space. */
@AutoService(ModCommand.class)
public final class SpaceCommand implements ModCommand {

    private final GiveUpModule givingUp;
    private final Translations translations;

    public SpaceCommand(GiveUpModule givingUp, Translations translations) {
        this.givingUp = givingUp;
        this.translations = translations;
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("space")
                .description("Ways out when you are lost in space")
                .arg("action", ArgType.GREEDY_STRING, "giveup, then giveup confirm")
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerId player = context.sender().player().orElseThrow().id();
        String text = switch (context.string("action").strip().toLowerCase(Locale.ROOT)) {
            case "giveup" -> giveUp(givingUp.ask(player), "asks");
            case "giveup confirm" -> giveUp(givingUp.confirm(player), "done");
            default -> "usage";
        };
        return Result.success(Reply.of(translations.text(player, "multiversaltale.space." + text)));
    }

    private static String giveUp(Answer answer, String ok) {
        return "giveup." + (answer == Answer.OK ? ok : answer.name().toLowerCase(Locale.ROOT));
    }
}
