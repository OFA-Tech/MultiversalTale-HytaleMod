package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.application.component.ModCommand;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.command.ArgType;
import net.ofatech.multiversaltale.domain.ports.command.CommandContext;
import net.ofatech.multiversaltale.domain.ports.command.CommandSpec;
import net.ofatech.multiversaltale.domain.ports.command.Reply;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.result.Result;

/** Stations from the chat; the Stations page does the same. */
@AutoService(ModCommand.class)
public final class StationCommand implements ModCommand {

    private final StationModule stations;
    private final Players players;
    private final Map<String, Verb> verbs;

    public StationCommand(StationModule stations, Players players) {
        this.stations = stations;
        this.players = players;
        this.verbs = Verb.table(
                Verb.of(this::create, "create <name>"),
                Verb.of(this::go, "go", "go <name>"),
                Verb.of(this::rename, "rename <name>"),
                Verb.of(this::invite, "invite <player>"),
                Verb.of(this::remove, "remove <player>"),
                Verb.of(this::leave, "leave <name>"),
                Verb.of(this::handOver, "handover <player>", "handover <player> confirm"),
                Verb.of(this::close, "close", "close confirm"),
                Verb.of(this::follow, "follow", "follow <body>", "follow <body> confirm"));
    }

    @Override
    public CommandSpec spec() {
        return CommandSpec.named("station")
                .description("Your space station")
                .optionalArg("action", ArgType.GREEDY_STRING, Verb.forms(verbs))
                .requirePlayer();
    }

    @Override
    public Result<Reply> execute(CommandContext context) {
        PlayerId player = context.sender().player().orElseThrow().id();
        String action =
                context.arg("action").map(String::valueOf).orElse("").strip().replaceAll("\\s+", " ");
        String[] parts = action.split(" ", 2);
        Verb verb = verbs.get(parts[0].toLowerCase(Locale.ROOT));
        String text;
        if (action.isEmpty()) {
            text = list(player);
        } else {
            text = verb == null
                    ? stations.text(player, "usage")
                    : verb.run().apply(player, parts.length > 1 ? parts[1] : "");
        }
        return Result.success(text.isEmpty() ? Reply.none() : Reply.of(text));
    }

    private String list(PlayerId player) {
        List<Station> mine = stations.stations(player);
        return mine.isEmpty()
                ? stations.text(player, "none") + " " + stations.price(player)
                : mine.stream()
                        .map(station -> station.name() + " (" + stations.nameOf(station.owner()) + ")")
                        .collect(Collectors.joining(", "));
    }

    private Optional<Station> owned(PlayerId player) {
        return stations.stations(player).stream()
                .filter(station -> station.owner().equals(player))
                .findFirst();
    }

    private Optional<Station> named(PlayerId player, String name) {
        return stations.stations(player).stream()
                .filter(station -> station.name().equalsIgnoreCase(name))
                .findFirst();
    }

    private String create(PlayerId player, String name) {
        return name.isEmpty()
                ? stations.text(player, "usage")
                : stations.create(player, name).getNow("");
    }

    private String go(PlayerId player, String name) {
        Optional<Station> to = name.isEmpty()
                ? owned(player).or(() -> {
                    List<Station> all = stations.stations(player);
                    return all.size() == 1 ? Optional.of(all.getFirst()) : Optional.empty();
                })
                : named(player, name);
        return to.map(station -> stations.go(player, station.id()).getNow(""))
                .orElseGet(() -> stations.text(player, name.isEmpty() ? "which" : "unknown"));
    }

    private String mine(PlayerId player, Function<Station, String> then) {
        List<Station> owned = stations.stations(player).stream()
                .filter(station -> station.owner().equals(player))
                .toList();
        if (owned.size() > 1) {
            return stations.text(player, "several");
        }
        return owned.isEmpty() ? stations.text(player, "none") : then.apply(owned.getFirst());
    }

    private String rename(PlayerId player, String name) {
        return name.isEmpty()
                ? stations.text(player, "usage")
                : mine(player, station -> stations.rename(player, station.id(), name));
    }

    private String invite(PlayerId player, String name) {
        PlayerId other = players.findByName(name).map(PlayerInfo::id).orElse(null);
        return mine(player, station -> stations.invite(player, station.id(), other));
    }

    /** By name, so that a member who is offline can be removed. */
    private Optional<PlayerId> member(Station station, String name) {
        return station.members().stream()
                .filter(member -> stations.nameOf(member).equalsIgnoreCase(name))
                .findFirst();
    }

    private String remove(PlayerId player, String name) {
        return mine(
                player,
                station -> stations.remove(
                        player, station.id(), member(station, name).orElse(null)));
    }

    private String leave(PlayerId player, String name) {
        return named(player, name)
                .map(station -> stations.remove(player, station.id(), player))
                .orElseGet(() -> stations.text(player, "unknown"));
    }

    private String handOver(PlayerId player, String rest) {
        boolean sure = rest.endsWith(" confirm");
        String name = sure ? rest.substring(0, rest.length() - " confirm".length()) : rest;
        return mine(player, station -> {
            PlayerId member = member(station, name).orElse(null);
            return sure || member == null
                    ? stations.handOver(player, station.id(), member)
                    : stations.text(player, "confirm_handover");
        });
    }

    /** A body by its name or the end of its id; "none" is nothing. */
    private String follow(PlayerId player, String rest) {
        boolean sure = rest.endsWith(" confirm");
        String wanted = sure ? rest.substring(0, rest.length() - " confirm".length()) : rest;
        return mine(player, station -> {
            Map<String, String> choices = stations.follows(player, station.id());
            if (choices.isEmpty()) {
                return stations.text(player, "unavailable");
            }
            if (wanted.isEmpty()) {
                return choices.entrySet().stream()
                        .map(choice -> word(choice)
                                + (choice.getKey().equals(station.link()) ? " *" : "")
                                + " (" + choice.getValue() + ")")
                        .collect(Collectors.joining(", "));
            }
            // Bodies first: a micro-planet's owner may have named it like one.
            Optional<String> body = choices.entrySet().stream()
                    .sorted(Comparator.comparing(choice -> station(choice.getKey())))
                    .filter(choice -> word(choice).equalsIgnoreCase(wanted)
                            || name(choice.getValue()).equalsIgnoreCase(wanted))
                    .map(Map.Entry::getKey)
                    .findFirst();
            if (body.isEmpty()) {
                return stations.text(player, "notoffered");
            }
            return sure
                    ? stations.follow(player, station.id(), body.get())
                    : stations.preview(player, station.id(), body.get()).getNow(stations.working(player));
        });
    }

    /** A micro-planet's choice has its station's id, which says nothing: its name is the word. */
    private static boolean station(String id) {
        return !id.isEmpty() && id.indexOf(':') < 0;
    }

    private static String word(Map.Entry<String, String> choice) {
        String id = choice.getKey();
        if (station(id)) {
            return name(choice.getValue());
        }
        return id.isEmpty() ? "none" : id.substring(id.indexOf(':') + 1);
    }

    /** The label without the distance after its last comma. */
    private static String name(String label) {
        int far = label.lastIndexOf(',');
        return far < 0 ? label : label.substring(0, far);
    }

    private String close(PlayerId player, String rest) {
        return mine(player, station -> switch (rest) {
            case "" -> stations.text(player, "confirm_close");
            case "confirm" -> stations.close(player, station.id());
            default -> stations.text(player, "usage");
        });
    }
}
