package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.ports.command.ArgType;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.command.Reply;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.result.Result;

/** {@code /realm enter <id>} and {@code /realm leave}; the Places page does the same. */
@AutoService(ModCommand.class)
public final class RealmCommand implements ModCommand {

    private final RealmModule realms;
    private final Movers movers;
    private final Map<String, Verb> verbs;

    public RealmCommand(RealmModule realms, Movers movers) {
        this.realms = realms;
        this.movers = movers;
        this.verbs = Verb.table(Verb.of(this::enter, "enter <realm>"), Verb.of(this::leave, "leave"));
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("realm")
                .description("Enter or leave a realm, a layer of the world")
                .optionalArg("action", ArgType.GREEDY_STRING, Verb.forms(verbs))
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerId player = context.sender().player().orElseThrow().id();
        String action =
                context.arg("action").map(String::valueOf).orElse("").strip().toLowerCase(Locale.ROOT);
        String[] parts = action.split(" ", 2);
        Verb verb = verbs.get(parts[0]);
        String text = verb == null ? usage(player) : verb.run().apply(player, parts.length > 1 ? parts[1] : "");
        return Result.success(Reply.of(text));
    }

    private String enter(PlayerId player, String id) {
        return id.isEmpty() ? usage(player) : realms.answer(player, realms.ask(player, id));
    }

    private String leave(PlayerId player, String rest) {
        return !rest.isEmpty() ? usage(player) : realms.said(player, realms.leave(player) ? "back" : "none");
    }

    private String usage(PlayerId player) {
        String here = movers.feet(player)
                .map(feet -> realms.in(feet.world()).stream().map(Realm::id).collect(Collectors.joining(", ")))
                .filter(ids -> !ids.isEmpty())
                .orElseGet(() -> realms.said(player, "none_here"));
        return realms.said(player, "usage").replace("{realms}", here);
    }
}
