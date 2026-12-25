package net.ofatech.multiversaltale.application.sky;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.model.sky.MoonNow;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.result.Result;

/** The sky of the world a player is in, in words and buttons: for the Places page and the /places command. */
public final class SkyPanel {

    static final List<String> TEXTS = List.of(
            "sky.quiet",
            "sky.running",
            "sky.days",
            "sky.hours",
            "sky.later",
            "sky.byhand",
            "sky.sun_down",
            "sky.moon_down",
            "sky.wait.solar",
            "sky.wait.lunar",
            "sky.wait.solar.never",
            "sky.wait.lunar.never",
            "sky.often.real",
            "sky.often.more",
            "sky.often.first",
            "sky.no_moon",
            "sky.moon.up",
            "sky.moon.down",
            "moon.new",
            "moon.waxing_crescent",
            "moon.first_quarter",
            "moon.waxing_gibbous",
            "moon.full",
            "moon.waning_gibbous",
            "moon.last_quarter",
            "moon.waning_crescent",
            "sky.start",
            "sky.stop",
            "sky.started",
            "sky.stopped",
            "sky.none",
            "sky.unknown",
            "sky.nothing",
            "sky.not_allowed",
            "sky.usage",
            "sky.season",
            "sky.season.begins",
            "sky.season.faster",
            "sky.season.slower",
            "sky.season.same",
            "sky.storm",
            "sky.aurora");

    private final SkyRunner runner;
    private final Movers movers;
    private final Translations translations;
    private final Permissions permissions;

    public SkyPanel(SkyRunner runner, Movers movers, Translations translations, Permissions permissions) {
        this.runner = runner;
        this.movers = movers;
        this.translations = translations;
        this.permissions = permissions;
    }

    /** Buttons only for those who may press them; both lists empty where there is no sky to tell of. */
    public record Part(List<String> lines, List<PlacesView.Button> buttons) {}

    public Part part(PlayerId player) {
        Optional<String> world = world(player);
        Optional<SkyRunner.Sight> found = world.flatMap(runner::sight);
        List<String> lines = new ArrayList<>();
        world.flatMap(runner::moon).ifPresent(moon -> lines.add(moon(player, moon)));
        if (found.isEmpty()) {
            return new Part(List.copyOf(lines), List.of());
        }
        SkyRunner.Sight sight = found.get();
        if (lines.isEmpty()) {
            lines.add(text(player, "sky.no_moon"));
        }
        sight.season()
                .ifPresent(season -> lines.add(
                        0,
                        text(player, "sky.season")
                                .replace(
                                        "{season}", name(player, season.season().name()))
                                .replace("{day}", String.valueOf(season.day()))
                                .replace("{left}", String.valueOf(season.daysLeft()))));
        if (sight.events()) {
            lines.add(sight.now()
                    .map(now -> text(player, "sky.running")
                            .replace("{event}", name(player, now.event().name())))
                    .orElseGet(() -> text(player, "sky.quiet")));
        }
        for (SkyRunner.Coming coming : sight.coming()) {
            lines.add(line(player, coming, sight.day()));
        }
        sight.eclipses().ifPresent(rules -> {
            lines.add(often(player, rules));
            lines.add(wait(player, "sky.wait.solar", sight.solarWait()));
            lines.add(wait(player, "sky.wait.lunar", sight.lunarWait()));
        });
        List<PlacesView.Button> buttons = new ArrayList<>();
        if (sight.events() && permissions.has(player, SkyRunner.RUN)) {
            for (SkyRunner.Coming coming : sight.coming()) {
                buttons.add(new PlacesView.Button(
                        "sky:start:" + coming.event().id(),
                        text(player, "sky.start")
                                .replace("{event}", name(player, coming.event().name())),
                        true));
            }
            buttons.add(new PlacesView.Button(
                    "sky:stop:" + sight.shown().orElse(""),
                    text(player, "sky.stop"),
                    sight.now().isPresent()));
        }
        return new Part(List.copyOf(lines), List.copyOf(buttons));
    }

    public String text(PlayerId player) {
        Part part = part(player);
        return part.lines().isEmpty() ? text(player, "sky.none") : String.join("\n", part.lines());
    }

    /** @param name the event's id, the part after the colon, or its name in the player's language */
    public String start(PlayerId player, String name) {
        String world = world(player).orElse("");
        String wanted = plain(name.replaceFirst("^--event=", ""));
        Optional<SkyEvent> found = runner.events(world).stream()
                .filter(event -> {
                    String id = event.id();
                    return wanted.equals(plain(id))
                            || wanted.equals(plain(id.substring(id.indexOf(':') + 1)))
                            || wanted.equals(plain(name(player, event.name())));
                })
                .findFirst();
        String id = found.map(SkyEvent::id).orElse(name);
        Result<Void> started = runner.start(player, world, id);
        return started.isSuccess()
                ? text(player, "sky.started")
                        .replace("{event}", name(player, found.orElseThrow().name()))
                : why(player, started);
    }

    public String stop(PlayerId player) {
        return said(player, runner.stop(player, world(player).orElse("")));
    }

    /** What the button of a page does: it stops only what the page showed. */
    public String stop(PlayerId player, String seen) {
        return said(player, runner.stop(player, world(player).orElse(""), seen));
    }

    private String said(PlayerId player, Result<Void> stopped) {
        return stopped.isSuccess() ? text(player, "sky.stopped") : why(player, stopped);
    }

    private String why(PlayerId player, Result<Void> result) {
        String key = switch (result.error().code()) {
            case "Sky.NotAllowed" -> "sky.not_allowed";
            case "Sky.UnknownEvent" -> "sky.unknown";
            case "Sky.Nothing" -> "sky.nothing";
            default -> "sky.none";
        };
        return text(player, key);
    }

    private String line(PlayerId player, SkyRunner.Coming coming, double day) {
        String event = name(player, coming.event().name());
        String line;
        if (coming.event().when() == SkyMoment.NEVER) {
            line = text(player, "sky.byhand");
        } else if (coming.days().isEmpty()) {
            line = text(player, "sky.later");
        } else {
            double days = coming.days().getAsDouble();
            line = days < 1
                    ? text(player, "sky.hours").replace("{n}", String.valueOf((long) Math.ceil(days * 24)))
                    : text(player, "sky.days").replace("{n}", String.valueOf((long) days));
        }
        // Said before the button is pressed: a sky event can be started at any hour.
        double hour = day - Math.floor(day);
        // Where the moon stands, not who gives light: up from 0.8 of one day to 0.2 of the next.
        boolean moonUp = hour < 0.2 || hour >= 0.8;
        if (coming.event().when() == SkyMoment.SOLAR_ECLIPSE && !runner.sunUp(day)) {
            line += " " + text(player, "sky.sun_down");
        } else if (coming.event().when() == SkyMoment.LUNAR_ECLIPSE && !moonUp) {
            line += " " + text(player, "sky.moon_down");
        }
        return line.replace("{event}", event);
    }

    private String wait(PlayerId player, String key, OptionalDouble days) {
        return days.isPresent()
                ? text(player, key).replace("{n}", String.valueOf((long) Math.ceil(days.getAsDouble())))
                : text(player, key + ".never");
    }

    private String often(PlayerId player, SkyRules rules) {
        String key = switch (rules.eclipses()) {
            case REAL -> "sky.often.real";
            case OFTEN -> "sky.often.more";
            case RARE -> "sky.often.first";
        };
        double days = rules.month().days();
        return text(player, key)
                .replace("{days}", days == Math.rint(days) ? String.valueOf((long) days) : String.valueOf(days));
    }

    private String moon(PlayerId player, MoonNow moon) {
        return text(player, moon.up() ? "sky.moon.up" : "sky.moon.down")
                .replace("{phase}", text(player, "moon." + moon.phase().name().toLowerCase(Locale.ROOT)))
                .replace("{lit}", String.valueOf(Math.round(moon.lit() * 100)));
    }

    private Optional<String> world(PlayerId player) {
        return movers.feet(player).map(feet -> feet.world());
    }

    private String name(PlayerId player, String key) {
        return translations.text(player, key);
    }

    private String text(PlayerId player, String key) {
        return translations.text(player, "multiversaltale." + key);
    }

    private static String plain(String name) {
        return name.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
    }
}
