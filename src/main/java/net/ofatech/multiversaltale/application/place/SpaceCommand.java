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
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.result.Result;

/** What players can do while they are lost in space. */
@AutoService(ModCommand.class)
public final class SpaceCommand implements ModCommand {

    private final GiveUpModule givingUp;
    private final CallModule calls;
    private final PlacesModule places;
    private final Translations translations;
    private final RescueModule rescue;
    private final Players players;
    private final SpaceModule space;

    public SpaceCommand(
            GiveUpModule givingUp,
            CallModule calls,
            PlacesModule places,
            Translations translations,
            RescueModule rescue,
            Players players,
            SpaceModule space) {
        this.givingUp = givingUp;
        this.calls = calls;
        this.places = places;
        this.translations = translations;
        this.rescue = rescue;
        this.players = players;
        this.space = space;
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("space")
                .description("Ways out when you are lost in space")
                .optionalArg(
                        "action",
                        ArgType.GREEDY_STRING,
                        "call, call group, call near, call auto on, call auto off, help <player>, help <player> pull,"
                                + " help stop, return, giveup")
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerId player = context.sender().player().orElseThrow().id();
        String action = context.arg("action")
                .map(String::valueOf)
                .orElse("")
                .strip()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
        if (action.isEmpty()) {
            space.open(player);
            return Result.success(Reply.none());
        }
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
            default -> action.startsWith("help ") ? help(player, action.split(" ")) : "usage";
        };
        return Result.success(Reply.of(translations.text(player, "multiversaltale.space." + text)));
    }

    private String help(PlayerId player, String[] words) {
        if (words.length == 2 && words[1].equals("stop")) {
            return answer(rescue.letGo(player));
        }
        boolean pull = words.length == 3 && words[2].equals("pull");
        if (words.length != 2 && !pull) {
            return "usage";
        }
        return players.findByName(words[1])
                .map(other -> answer(pull ? rescue.pull(player, other.id()) : rescue.shareAir(player, other.id())))
                .orElse("help.unknown");
    }

    private static String answer(RescueModule.Answer answer) {
        return "help." + answer.name().toLowerCase(Locale.ROOT);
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
