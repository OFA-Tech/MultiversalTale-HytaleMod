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
import net.ofatech.multiversaltale.domain.result.Result;

/** Opens the Places page, or does what one of its buttons does. */
@AutoService(ModCommand.class)
public final class PlacesCommand implements ModCommand {

    private final PlacesModule places;
    private final Map<String, Verb> verbs;

    public PlacesCommand(PlacesModule places) {
        this.places = places;
        this.verbs = Verb.table(
                Verb.of(places::go, "go <place>"),
                Verb.of((player, rest) -> places.back(player), "back"),
                Verb.of(places::info, "info <place>"),
                Verb.of(places::sky, "sky", "sky start <event>", "sky start --event=<id>", "sky stop"),
                Verb.of((player, rest) -> places.reload(player), "reload"));
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("places")
                .description("Travel to other places and back")
                .optionalArg("action", ArgType.GREEDY_STRING, Verb.forms(verbs))
                // Hytale refuses a --name it was not told of; what was typed is read with the rest.
                .optionalArg("event", ArgType.STRING, "with sky start: the event, as --event=<id>")
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerId player = context.sender().player().orElseThrow().id();
        String words = context.arg("action").map(Object::toString).orElse("").strip();
        if (words.isEmpty()) {
            places.openPage(player);
            return Result.success(Reply.none());
        }
        String[] parts = words.split("\\s+", 2);
        Verb verb = verbs.get(parts[0].toLowerCase(Locale.ROOT));
        String text = verb == null
                ? places.text(player, "places.usage")
                : verb.run().apply(player, parts.length > 1 ? parts[1] : "");
        return Result.success(text.isEmpty() ? Reply.none() : Reply.of(text));
    }
}
