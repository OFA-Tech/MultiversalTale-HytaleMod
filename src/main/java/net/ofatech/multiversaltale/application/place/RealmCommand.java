package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Locale;
import java.util.Map;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.command.ArgType;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.command.Reply;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.result.Result;

/** {@code /realm enter|leave|watch|unwatch}; the Places page does the same. */
@AutoService(ModCommand.class)
public final class RealmCommand implements ModCommand {

    private final RealmModule realms;
    private final Movers movers;
    private final Map<String, Verb> verbs;

    public RealmCommand(RealmModule realms, Movers movers) {
        this.realms = realms;
        this.movers = movers;
        this.verbs = Verb.table(
                Verb.of(this::enter, "enter <layer or own-land realm>"),
                Verb.of(this::leave, "leave"),
                Verb.of(this::watch, "watch <layer>"),
                Verb.of(this::unwatch, "unwatch"));
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("realm")
                .description("Enter or leave a realm (a hidden layer or its own world), or watch a hidden layer")
                .optionalArg("action", ArgType.GREEDY_STRING, Verb.forms(verbs))
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerId player = context.sender().player().orElseThrow().id();
        String action =
                context.arg("action").map(String::valueOf).orElse("").strip().toLowerCase(Locale.ROOT);
        if (!action.equals("leave") && realms.exitOnly(player)) {
            return Result.success(Reply.of(realms.said(player, "leave_only")));
        }
        String[] parts = action.split(" ", 2);
        Verb verb = verbs.get(parts[0]);
        String text = verb == null ? usage(player) : verb.run().apply(player, parts.length > 1 ? parts[1] : "");
        return Result.success(Reply.of(text));
    }

    private String enter(PlayerId player, String id) {
        return id.isEmpty() ? usage(player) : realms.askToEnter(player, id);
    }

    private String leave(PlayerId player, String rest) {
        if (!rest.isEmpty()) {
            return usage(player);
        }
        // Whoever only watches means to stop that.
        if (realms.unwatch(player)) {
            return realms.said(player, "unwatched");
        }
        return realms.askToLeave(player);
    }

    private String watch(PlayerId player, String id) {
        return id.isEmpty() ? usage(player) : realms.askToWatch(player, id);
    }

    private String unwatch(PlayerId player, String rest) {
        return !rest.isEmpty()
                ? usage(player)
                : realms.said(player, realms.unwatch(player) ? "unwatched" : "not_watching");
    }

    private String usage(PlayerId player) {
        String here = movers.feet(player)
                .map(feet -> String.join(", ", realms.offered(player, feet.world())))
                .filter(ids -> !ids.isEmpty())
                .orElseGet(() -> realms.said(player, "none_here"));
        return realms.said(player, "usage").replace("{realms}", here);
    }
}
