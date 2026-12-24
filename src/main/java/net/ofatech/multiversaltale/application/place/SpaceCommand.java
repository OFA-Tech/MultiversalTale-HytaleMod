package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Locale;
import java.util.Optional;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.application.place.CallModule.To;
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
    private final CallModule calls;
    private final PlacesModule places;
    private final Translations translations;

    public SpaceCommand(GiveUpModule givingUp, CallModule calls, PlacesModule places, Translations translations) {
        this.givingUp = givingUp;
        this.calls = calls;
        this.places = places;
        this.translations = translations;
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("space")
                .description("Ways out when you are lost in space")
                .arg(
                        "action",
                        ArgType.GREEDY_STRING,
                        "call, call group, call near, call auto on, call auto off, return, giveup")
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerId player = context.sender().player().orElseThrow().id();
        String action = context.string("action").strip().toLowerCase(Locale.ROOT);
        if (action.equals("return")) {
            String answer = places.backAsSurvivor(player);
            return Result.success(answer.isEmpty() ? Reply.none() : Reply.of(answer));
        }
        String text = switch (action) {
            case "giveup" -> giveUp(givingUp.ask(player), "asks");
            case "giveup confirm" -> giveUp(givingUp.confirm(player), "done");
            case "call" -> call(player, Optional.empty());
            case "call group" -> call(player, Optional.of(To.GROUP));
            case "call near" -> call(player, Optional.of(To.NEAR));
            case "call auto on" -> automatic(player, true);
            case "call auto off" -> automatic(player, false);
            default -> "usage";
        };
        return Result.success(Reply.of(translations.text(player, "multiversaltale.space." + text)));
    }

    private String call(PlayerId player, Optional<To> to) {
        return "call." + calls.call(player, to).name().toLowerCase(Locale.ROOT);
    }

    private String automatic(PlayerId player, boolean on) {
        calls.automatic(player, on);
        return on ? "call.auto_on" : "call.auto_off";
    }

    private static String giveUp(Answer answer, String ok) {
        return "giveup." + (answer == Answer.OK ? ok : answer.name().toLowerCase(Locale.ROOT));
    }
}
