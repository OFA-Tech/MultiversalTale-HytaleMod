package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.ofatech.controlcore.api.GuideApi;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.guide.GuideChapter;
import net.ofatech.controlcore.domain.model.guide.GuideEntry;
import net.ofatech.controlcore.domain.model.guide.GuideHit;
import net.ofatech.controlcore.domain.model.guide.GuidePart;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.controlcore.domain.result.Error;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.application.room.AirMakers;
import net.ofatech.multiversaltale.application.room.Machine;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Suit;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

/** The Guide pages are registered with ControlCore, translated in all three languages, with numbers from the code that owns them. */
class ControlCoreGuideTest {

    private static final List<String> LANGUAGES = List.of("en-US", "es-ES", "pt-BR");

    /** Captures the chapters a mod registers. */
    private static final class CapturingGuide implements GuideApi {
        final List<GuideChapter> registered = new ArrayList<>();
        Result<Void> registerResult = Result.success();

        @Override
        public GuideApi actingFor(PlayerId player) {
            return this;
        }

        @Override
        public Result<Void> register(String modId, GuideChapter chapter) {
            registered.add(chapter);
            return registerResult;
        }

        @Override
        public Result<Void> unregister(String modId, String chapterId) {
            return Result.success();
        }

        @Override
        public List<GuideChapter> chapters() {
            return List.copyOf(registered);
        }

        @Override
        public Optional<GuideEntry> entry(String id) {
            return Optional.empty();
        }

        @Override
        public Result<Void> unlock(PlayerId player, String key) {
            return Result.success();
        }

        @Override
        public Result<Void> lock(PlayerId player, String key) {
            return Result.success();
        }

        @Override
        public Set<String> unlocked(PlayerId player) {
            return Set.of();
        }

        @Override
        public CompletableFuture<Result<List<GuideHit>>> search(PlayerId player, String query) {
            return CompletableFuture.completedFuture(Result.success(List.of()));
        }

        @Override
        public Result<Void> bookmark(PlayerId player, String entryId) {
            return Result.success();
        }

        @Override
        public Result<Void> unbookmark(PlayerId player, String entryId) {
            return Result.success();
        }

        @Override
        public List<String> bookmarks(PlayerId player) {
            return List.of();
        }

        @Override
        public Optional<String> lastRead(PlayerId player) {
            return Optional.empty();
        }

        @Override
        public Result<Void> open(PlayerId player, String entryId) {
            return Result.failure(Error.notFound("x", Text.of("x")));
        }
    }

    /** A log that remembers what was warned. */
    private static final class RememberingLog implements Log {
        final List<String> warned = new ArrayList<>();

        @Override
        public void debug(String message) {}

        @Override
        public void info(String message) {}

        @Override
        public void warn(String message) {
            warned.add(message);
        }

        @Override
        public void error(String message, Throwable cause) {}
    }

    private final CapturingGuide guide = new CapturingGuide();
    private final RememberingLog log = new RememberingLog();

    @Test
    void registersTheFourGuidePagesUnderTheModId() {
        ControlCoreGuide.connect(guide, log);

        assertThat(guide.registered)
                .extracting(GuideChapter::id)
                .containsExactlyInAnyOrder(
                        "multiversaltale:guide.places",
                        "multiversaltale:guide.dangers",
                        "multiversaltale:guide.suits",
                        "multiversaltale:guide.rooms");
        for (GuideChapter chapter : guide.registered) {
            assertThat(chapter.mod()).isEqualTo("multiversaltale");
            assertThat(chapter.entries()).hasSize(1);
            assertThat(chapter.entries().get(0).id()).isEqualTo(chapter.id());
        }
    }

    @Test
    void everyGuideTextKeyExistsInEveryLanguage() {
        ControlCoreGuide.connect(guide, log);
        var english = Lang.read("en-US");
        for (String language : LANGUAGES) {
            var texts = Lang.read(language);
            allKeys().forEach(key -> assertThat(texts).as(language + " " + key).containsKey(key));
        }
        assertThat(english).isNotEmpty();
    }

    @Test
    void everyGuideTextIsTranslatedNotJustEnglish() {
        ControlCoreGuide.connect(guide, log);
        var english = Lang.read("en-US");
        for (String language : List.of("es-ES", "pt-BR")) {
            var translated = Lang.read(language);
            allKeys().forEach(key -> {
                assertThat(translated.get(key))
                        .as(language + " " + key)
                        .isNotBlank()
                        .isNotEqualTo(english.get(key));
            });
        }
    }

    @Test
    void noGuideIdExceedsTheSixtyFourCharacterLimit() {
        ControlCoreGuide.connect(guide, log);
        for (GuideChapter chapter : guide.registered) {
            assertThat(chapter.id())
                    .as(chapter.id())
                    .hasSizeLessThanOrEqualTo(net.ofatech.controlcore.domain.model.guide.GuideIds.MAX_LENGTH);
            assertThat(chapter.entries().get(0).id())
                    .as(chapter.id())
                    .hasSizeLessThanOrEqualTo(net.ofatech.controlcore.domain.model.guide.GuideIds.MAX_LENGTH);
        }
    }

    /** The numbers the guide shows come from the code that owns them, so a changed rule changes the text. */
    @Test
    void theShownNumbersMatchTheCodeThatOwnsThem() {
        ControlCoreGuide.connect(guide, log);
        var english = Lang.read("en-US");

        String pressure = shown(partText("multiversaltale.guide.dangers.pressure.value"), english);
        assertThat(pressure)
                .isEqualTo("Fills in " + seconds(Danger.PRESSURE)
                        + " s at its strongest and normal speed. You pass out, then die about "
                        + deathSeconds(Danger.PRESSURE) + " s later."
                        + " A suit with gas, or a room with air, stops it.");

        String cold = shown(partText("multiversaltale.guide.dangers.cold.value"), english);
        assertThat(cold)
                .isEqualTo(
                        "At its strongest and normal speed: warning at "
                                + warningSeconds(Danger.COLD) + " s, full at "
                                + seconds(Danger.COLD) + " s."
                                + " A suit, or a room with air, stops it. If the server turns on Cold water, water on a freezing place is the strongest cold.");

        String heat = shown(partText("multiversaltale.guide.dangers.heat.value"), english);
        assertThat(heat)
                .isEqualTo("At its strongest and normal speed: warning at "
                        + warningSeconds(Danger.HEAT) + " s, full at "
                        + seconds(Danger.HEAT) + " s."
                        + " A suit, or a room with air, stops it.");

        String fills = shown(partText("multiversaltale.guide.rooms.fills.value"), english);
        assertThat(fills).isEqualTo("Fills in " + Machine.FILLING.getSeconds() + " s for a closed room.");

        String limit = shown(partText("multiversaltale.guide.rooms.limit.value"), english);
        assertThat(limit).isEqualTo("You can have " + AirMakers.MOST_EACH + " Air Makers.");

        String suit = shown(partText("multiversaltale.guide.suits.body"), english);
        assertThat(suit).contains("holds " + Suit.BASIC_GAS / 60 + " minutes of gas");
    }

    private static int seconds(Danger danger) {
        return (int) Math.round(danger.secondsToFull());
    }

    private static int deathSeconds(Danger danger) {
        return (int) Math.round(1 / danger.harmPerSecond());
    }

    private static int warningSeconds(Danger danger) {
        return (int) Math.round(danger.firstSign() * danger.secondsToFull());
    }

    /** Whether the suit text mentions gas matches whether the danger actually needs gas. */
    @Test
    void theSuitWordingMatchesWhetherTheDangerNeedsGas() {
        ControlCoreGuide.connect(guide, log);
        for (Danger danger : Danger.OURS) {
            String valueShown =
                    shown(partValue("multiversaltale.guide.suits." + danger.path() + ".value"), Lang.read("en-US"));
            boolean needsGas = danger.needsGas();
            if (needsGas) {
                assertThat(valueShown).as(danger.id()).contains("while the suit has gas");
            } else {
                assertThat(valueShown).as(danger.id()).doesNotContain("while the suit has gas");
            }
        }
        Map<String, String> without =
                Map.of("en-US", "even with no gas", "es-ES", "incluso sin gas", "pt-BR", "mesmo sem gás");
        without.forEach((language, words) -> Danger.OURS.stream()
                .filter(danger -> !danger.needsGas())
                .forEach(danger -> assertThat(
                                Lang.read(language).get("multiversaltale.guide.suits." + danger.path() + ".value"))
                        .as(language + " " + danger.id())
                        .contains(words)));
        // Radiation's danger page says it too.
        String radiation = shown(partValue("multiversaltale.guide.dangers.radiation.value"), Lang.read("en-US"));
        assertThat(radiation).contains("even with no gas");
    }

    /** The value text of the part whose key starts with the given key, rendered to English. */
    private Text partValue(String key) {
        for (GuideChapter chapter : guide.registered) {
            for (GuideEntry entry : chapter.entries()) {
                for (GuidePart part : entry.parts()) {
                    if (part.value().key().map(k -> k.equals(key)).orElse(false)) {
                        return part.value();
                    }
                }
            }
        }
        throw new AssertionError("No part value with key " + key);
    }

    @Test
    void noPlaceholderIsLeftUnfilled() {
        ControlCoreGuide.connect(guide, log);
        for (String language : LANGUAGES) {
            var texts = Lang.read(language);
            for (GuideChapter chapter : guide.registered) {
                for (GuideEntry entry : chapter.entries()) {
                    for (GuidePart part : entry.parts()) {
                        for (Text text : List.of(part.text(), part.value())) {
                            if (text.key().isEmpty()) {
                                continue;
                            }
                            String rendered = shown(text, texts);
                            assertThat(rendered).as(language + " " + text.key()).doesNotContain("{");
                        }
                    }
                }
            }
        }
    }

    /** No replacement character or byte-order mark: every accented letter is real UTF-8. */
    @Test
    void noReplacementCharacterOrBomInAnyLanguage() {
        char[] bad = {'\uFFFD', '\uFEFF'};
        for (String language : LANGUAGES) {
            String file = "/Server/Languages/" + language + "/multiversaltale.lang";
            try (var in = new java.io.InputStreamReader(
                    ControlCoreGuideTest.class.getResourceAsStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
                StringBuilder content = new StringBuilder();
                int read;
                while ((read = in.read()) >= 0) {
                    content.append((char) read);
                }
                for (char c : bad) {
                    assertThat(content.toString()).as(language).doesNotContain(String.valueOf(c));
                }
            } catch (java.io.IOException e) {
                throw new AssertionError("Cannot read " + file, e);
            }
        }
    }

    /** The recipe amounts in the text match MT_Space_Suit.json. */
    @Test
    void theSuitRecipeMatchesTheItemJson() throws Exception {
        ControlCoreGuide.connect(guide, log);
        var english = Lang.read("en-US");
        String suit = shown(partText("multiversaltale.guide.suits.body"), english);

        JsonObject item = json("/Server/Item/Items/MultiversalTale/MT_Space_Suit.json");
        JsonArray inputs = item.getAsJsonObject("Recipe").getAsJsonArray("Input");
        Map<String, Double> byItem = new HashMap<>();
        for (var input : inputs) {
            JsonObject o = input.getAsJsonObject();
            byItem.merge(o.get("ItemId").getAsString(), o.get("Quantity").getAsDouble(), Double::sum);
        }
        assertThat(suit).contains(byItem.get("Ingredient_Bar_Iron").intValue() + " iron bars");
        assertThat(suit).contains(byItem.get("Ingredient_Leather_Light").intValue() + " light leather");
        assertThat(suit).contains(byItem.get("Ingredient_Fabric_Scrap_Linen").intValue() + " linen scraps");
    }

    /** A refused registration is logged, as ControlCore's own guide does. */
    @Test
    void aRefusedRegistrationIsLogged() {
        guide.registerResult = Result.failure(Error.validation(
                "Guide.DuplicateEntry", net.ofatech.controlcore.domain.model.text.Text.key("x", "already there")));

        ControlCoreGuide.connect(guide, log);

        assertThat(log.warned).anyMatch(message -> message.contains("guide.places"));
    }

    /** The English in the code is what a player without the key would read, so it must be the en-US line. */
    @Test
    void theEnglishInTheCodeIsTheEnUsLine() {
        ControlCoreGuide.connect(guide, log);
        var english = Lang.read("en-US");
        for (GuideChapter chapter : guide.registered) {
            List<Text> texts = new ArrayList<>(List.of(chapter.title()));
            for (GuideEntry entry : chapter.entries()) {
                texts.add(entry.title());
                for (GuidePart part : entry.parts()) {
                    texts.add(part.text());
                    texts.add(part.value());
                }
            }
            texts.stream()
                    .filter(text -> text.key().isPresent())
                    .forEach(text -> assertThat(text.fallbackText())
                            .as(text.key().get())
                            .isEqualTo(text.format(english.get(text.key().get()))));
        }
    }

    private Text partText(String key) {
        for (GuideChapter chapter : guide.registered) {
            for (GuideEntry entry : chapter.entries()) {
                for (GuidePart part : entry.parts()) {
                    if (part.text().key().map(k -> k.equals(key)).orElse(false)) {
                        return part.text();
                    }
                    if (part.value().key().map(k -> k.equals(key)).orElse(false)) {
                        return part.value();
                    }
                }
            }
        }
        throw new AssertionError("No part with text key " + key);
    }

    /** Renders a Text to English using the language file and the text's own placeholders. */
    private String shown(Text text, Map<String, String> english) {
        if (text.key().isEmpty()) {
            return text.fallbackText();
        }
        String template = english.get(text.key().get());
        return template == null ? "" : text.format(template);
    }

    /** Every translation key used by the registered pages, chapter and entries alike. */
    private List<String> allKeys() {
        List<String> keys = new ArrayList<>();
        for (GuideChapter chapter : guide.registered) {
            keys.addAll(collectKeys(chapter));
        }
        return keys;
    }

    private static List<String> collectKeys(GuideChapter chapter) {
        List<String> keys = new ArrayList<>();
        collectKeys(chapter.title(), keys);
        collectKeys(chapter.intro(), keys);
        for (GuideEntry entry : chapter.entries()) {
            collectKeys(entry.title(), keys);
            entry.group().ifPresent(group -> collectKeys(group, keys));
            entry.hint().ifPresent(hint -> collectKeys(hint, keys));
            for (GuidePart part : entry.parts()) {
                collectKeys(part.text(), keys);
                collectKeys(part.value(), keys);
            }
        }
        return keys;
    }

    private static void collectKeys(Text text, List<String> keys) {
        text.key().ifPresent(key -> keys.add(key));
    }

    private JsonObject json(String file) throws Exception {
        try (var in =
                new InputStreamReader(ControlCoreGuideTest.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    private ControlCoreGuideTest() {}
}
