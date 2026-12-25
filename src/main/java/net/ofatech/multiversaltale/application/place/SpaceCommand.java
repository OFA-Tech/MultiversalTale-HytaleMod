package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Locale;
import java.util.Map;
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
    private final Map<String, Verb> verbs;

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
        this.verbs = Verb.table(
                Verb.of(this::call, "call", "call group", "call near", "call auto on", "call auto off"),
                Verb.of(this::help, "help <player>", "help <player> pull", "help stop"),
                Verb.of(this::goBack, "return"),
                Verb.of(this::giveUp, "giveup", "giveup confirm"));
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("space")
                .description("Ways out when you are lost in space")
                .optionalArg("action", ArgType.GREEDY_STRING, Verb.forms(verbs))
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
        String[] parts = action.split(" ", 2);
        Verb verb = verbs.get(parts[0]);
        String text = verb == null ? said(player, "usage") : verb.run().apply(player, parts.length > 1 ? parts[1] : "");
        return Result.success(text.isEmpty() ? Reply.none() : Reply.of(text));
    }

    private String call(PlayerId player, String rest) {
        return said(
                player,
                switch (rest) {
                    case "" -> call(player, Optional.empty());
                    case "group" -> call(player, Optional.of(To.GROUP));
                    case "near" -> call(player, Optional.of(To.NEAR));
                    case "auto on" -> automatic(player, true);
                    case "auto off" -> automatic(player, false);
                    default -> "usage";
                });
    }

    private String help(PlayerId player, String rest) {
        String[] words = rest.split(" ");
        if (rest.equals("stop")) {
            return said(player, answer(rescue.letGo(player)));
        }
        boolean pull = words.length == 2 && words[1].equals("pull");
        if (rest.isEmpty() || words.length != 1 && !pull) {
            return said(player, "usage");
        }
        return said(
                player,
                players.findByName(words[0])
                        .map(other ->
                                answer(pull ? rescue.pull(player, other.id()) : rescue.shareAir(player, other.id())))
                        .orElse("help.unknown"));
    }

    private String goBack(PlayerId player, String rest) {
        return rest.isEmpty() ? places.backAsSurvivor(player) : said(player, "usage");
    }

    private String giveUp(PlayerId player, String rest) {
        return said(
                player,
                switch (rest) {
                    case "" -> giveUp(givingUp.ask(player), "asks");
                    case "confirm" -> giveUp(givingUp.confirm(player), "done");
                    default -> "usage";
                });
    }

    private String said(PlayerId player, String key) {
        return translations.text(player, "multiversaltale.space." + key);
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
