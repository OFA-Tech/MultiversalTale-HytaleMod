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

/** Opens the Places page, or does what one of its buttons does. */
@AutoService(ModCommand.class)
public final class PlacesCommand implements ModCommand {

    private final PlacesModule places;

    public PlacesCommand(PlacesModule places) {
        this.places = places;
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("places")
                .description("Travel to other places and back")
                .optionalArg(
                        "action",
                        ArgType.GREEDY_STRING,
                        "go <place>, back, info <place>, sky [start <event> | stop], reload")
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
        String place = parts.length > 1 ? parts[1] : "";
        String text = switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "go" -> places.go(player, place);
            case "back" -> places.back(player);
            case "info" -> places.info(player, place);
            case "sky" -> places.sky(player, place);
            case "reload" -> places.reload(player);
            default -> places.text(player, "places.usage");
        };
        return Result.success(text.isEmpty() ? Reply.none() : Reply.of(text));
    }
}
