package net.ofatech.multiversaltale.application.ghost;

import com.google.auto.service.AutoService;
import java.util.Locale;
import java.util.Map;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.application.place.Verb;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.command.ArgType;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.command.Reply;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.result.Result;

/** What a ghost can ask for. */
@AutoService(ModCommand.class)
public final class GhostCommand implements ModCommand {

    private final GhostModule ghosts;
    private final Translations translations;
    private final Map<String, Verb> verbs;

    public GhostCommand(GhostModule ghosts, Translations translations) {
        this.ghosts = ghosts;
        this.translations = translations;
        this.verbs = Verb.table(Verb.of(this::comeBack, "return"));
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("ghost")
                .description("Come back to life when you are a ghost")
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
        String text = verb == null ? said(player, "usage") : verb.run().apply(player, parts.length > 1 ? parts[1] : "");
        return Result.success(Reply.of(text));
    }

    private String comeBack(PlayerId player, String rest) {
        return said(player, !rest.isEmpty() ? "usage" : ghosts.comeBack(player) ? "back" : "none");
    }

    private String said(PlayerId player, String key) {
        return translations.text(player, "multiversaltale.ghost." + key);
    }
}
