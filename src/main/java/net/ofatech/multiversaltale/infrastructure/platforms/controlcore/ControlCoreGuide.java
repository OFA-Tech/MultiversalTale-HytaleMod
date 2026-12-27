package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.ArrayList;
import java.util.List;
import net.ofatech.controlcore.api.GuideApi;
import net.ofatech.controlcore.domain.model.guide.GuideChapter;
import net.ofatech.controlcore.domain.model.guide.GuideEntry;
import net.ofatech.controlcore.domain.model.guide.GuidePart;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.application.room.AirMakers;
import net.ofatech.multiversaltale.application.room.Machine;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The MultiversalTale pages of ControlCore's Guide: places, dangers, suits and rooms. */
final class ControlCoreGuide {

    private static final String MOD = "multiversaltale";
    private static final String CHAPTER = MOD + ":guide";
    private final GuideApi guide;
    private final Log log;
    /** One warning per refused chapter, like ControlCore's own guide does. */
    private final List<String> told = new ArrayList<>();

    private ControlCoreGuide(GuideApi guide, Log log) {
        this.guide = guide;
        this.log = log;
    }

    /** Registers the guide pages once ControlCore is set up, logging any refusal. */
    static void connect(GuideApi guide, Log log) {
        new ControlCoreGuide(guide, log).registerAll();
    }

    private void registerAll() {
        register(placesChapter());
        register(dangersChapter());
        register(suitsChapter());
        register(roomsChapter());
    }

    private void register(GuideChapter chapter) {
        var result = guide.register(MOD, chapter);
        if (result.isFailure()) {
            if (told.add(chapter.id())) {
                log.warn("Guide: " + chapter.id() + " was not added: "
                        + result.error().message().fallbackText());
            }
        }
    }

    private static int seconds(Danger danger) {
        return (int) Math.round(danger.secondsToFull());
    }

    private static int warningSeconds(Danger danger) {
        return (int) Math.round(danger.firstSign() * danger.secondsToFull());
    }

    private static int deathSeconds(Danger danger) {
        return (int) Math.round(1 / danger.harmPerSecond());
    }

    private GuideChapter placesChapter() {
        return GuideChapter.of(
                CHAPTER + ".places", Text.key("multiversaltale.guide.places.title", "Places"), List.of(placesEntry()));
    }

    private GuideEntry placesEntry() {
        return GuideEntry.of(
                CHAPTER + ".places",
                Text.key("multiversaltale.guide.places.title", "Places"),
                List.of(
                        GuidePart.heading(Text.key("multiversaltale.guide.places.title", "Places")),
                        GuidePart.paragraph(Text.key(
                                "multiversaltale.guide.places.body",
                                "The Places page lists every world this mod adds, under its sun and its planet. It shows each"
                                        + " place's gravity, pressure, temperatures, sunlight and day length, its dangers, and whether you may travel"
                                        + " there.")),
                        GuidePart.fact(
                                Text.key("multiversaltale.guide.places.travel", "Travel"),
                                Text.key(
                                        "multiversaltale.guide.places.travel.value",
                                        "Open the Places page and press Go. An admin sets who may travel."))));
    }

    private GuideChapter dangersChapter() {
        return GuideChapter.of(
                CHAPTER + ".dangers",
                Text.key("multiversaltale.guide.dangers.title", "Dangers"),
                List.of(dangersEntry()));
    }

    private GuideEntry dangersEntry() {
        return GuideEntry.of(
                CHAPTER + ".dangers",
                Text.key("multiversaltale.guide.dangers.title", "Dangers"),
                List.of(
                        GuidePart.heading(Text.key("multiversaltale.guide.dangers.title", "Dangers")),
                        GuidePart.paragraph(
                                Text.key(
                                        "multiversaltale.guide.dangers.body",
                                        "Five dangers can harm you. All but radiation are off until an admin switches them on.")),
                        dangerFact(
                                "pressure",
                                "No pressure",
                                "Fills in {seconds} s at its strongest and normal speed. You pass out, then die about"
                                        + " {death} s later. A suit with gas, or a room with air, stops it.",
                                Danger.PRESSURE),
                        dangerFact(
                                "air",
                                "No air",
                                "Hytale's breath bar. A suit with gas, or a room with air, stops it.",
                                null),
                        dangerFact(
                                "cold",
                                "Cold",
                                "At its strongest and normal speed: warning at {warning} s, full at {seconds} s. A suit, or a room with air,"
                                        + " stops it. If the server turns on Cold water, water on a freezing place is the strongest cold.",
                                Danger.COLD),
                        dangerFact(
                                "heat",
                                "Heat",
                                "At its strongest and normal speed: warning at {warning} s, full at {seconds} s. A suit, or a room with air,"
                                        + " stops it.",
                                Danger.HEAT),
                        dangerFact(
                                "radiation",
                                "Radiation",
                                "Fills in {seconds} s at its strongest and normal speed. It stops natural healing and"
                                        + " counts for ScienceCore's dose. A suit reduces it by half, even with no gas.",
                                Danger.RADIATION)));
    }

    private GuidePart dangerFact(String key, String label, String value, Danger danger) {
        Text text = Text.key("multiversaltale.guide.dangers." + key + ".value", value);
        if (danger != null) {
            text = text.with("seconds", String.valueOf(seconds(danger)));
        }
        if (danger != null && value.contains("{warning}")) {
            text = text.with("warning", String.valueOf(warningSeconds(danger)));
        }
        if (danger != null && value.contains("{death}")) {
            text = text.with("death", String.valueOf(deathSeconds(danger)));
        }
        return GuidePart.fact(Text.key("multiversaltale.guide.dangers." + key + ".label", label), text);
    }

    private GuideChapter suitsChapter() {
        return GuideChapter.of(
                CHAPTER + ".suits", Text.key("multiversaltale.guide.suits.title", "Suits"), List.of(suitsEntry()));
    }

    private GuideEntry suitsEntry() {
        return GuideEntry.of(
                CHAPTER + ".suits",
                Text.key("multiversaltale.guide.suits.title", "Suits"),
                List.of(
                        GuidePart.heading(Text.key("multiversaltale.guide.suits.title", "Suits")),
                        GuidePart.paragraph(Text.key(
                                        "multiversaltale.guide.suits.body",
                                        "The Basic Space Suit is made at the Workbench from {iron} iron bars, {leather} light"
                                                + " leather and {linen} linen scraps. It also gives a Thruster Control. It holds {minutes} minutes"
                                                + " of gas and fills up again where there is air. The screen shows gas, speed and the distance to your"
                                                + " last foothold.")
                                .with("iron", "10")
                                .with("leather", "8")
                                .with("linen", "10")
                                .with("minutes", String.valueOf(Suit.BASIC_GAS / 60))),
                        suitFact("pressure", "Pressure", "Stops it fully while the suit has gas."),
                        suitFact("air", "Air", "Stops it fully while the suit has gas."),
                        suitFact("cold", "Cold", "Stops it fully, even with no gas."),
                        suitFact("heat", "Heat", "Stops it fully, even with no gas."),
                        suitFact("radiation", "Radiation", "Reduces it by half, even with no gas.")));
    }

    private GuidePart suitFact(String key, String label, String value) {
        return GuidePart.fact(
                Text.key("multiversaltale.guide.suits." + key + ".label", label),
                Text.key("multiversaltale.guide.suits." + key + ".value", value));
    }

    private GuideChapter roomsChapter() {
        return GuideChapter.of(
                CHAPTER + ".rooms", Text.key("multiversaltale.guide.rooms.title", "Rooms"), List.of(roomsEntry()));
    }

    private GuideEntry roomsEntry() {
        return GuideEntry.of(
                CHAPTER + ".rooms",
                Text.key("multiversaltale.guide.rooms.title", "Rooms"),
                List.of(
                        GuidePart.heading(Text.key("multiversaltale.guide.rooms.title", "Rooms")),
                        GuidePart.paragraph(Text.key(
                                        "multiversaltale.guide.rooms.body",
                                        "An Air Maker fills a closed room with air. Place it in a closed room and use it: after {seconds} s the"
                                                + " room holds air. You can have {count} Air Makers.")
                                .with("seconds", String.valueOf(Machine.FILLING.getSeconds()))
                                .with("count", String.valueOf(AirMakers.MOST_EACH))),
                        roomFact(
                                "fills",
                                "Fills",
                                "Fills in {seconds} s for a closed room.",
                                "seconds",
                                String.valueOf(Machine.FILLING.getSeconds())),
                        roomFact(
                                "breaks",
                                "Breaks",
                                "Break a wall and the air is gone after about {seconds} s, unless you close it first.",
                                "seconds",
                                String.valueOf(Machine.LEAKING.getSeconds())),
                        roomFact(
                                "limit",
                                "Limit",
                                "You can have {count} Air Makers.",
                                "count",
                                String.valueOf(AirMakers.MOST_EACH))));
    }

    private GuidePart roomFact(String key, String label, String value, String placeholder, String number) {
        return GuidePart.fact(
                Text.key("multiversaltale.guide.rooms." + key + ".label", label),
                Text.key("multiversaltale.guide.rooms." + key + ".value", value).with(placeholder, number));
    }
}
