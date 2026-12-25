package net.ofatech.multiversaltale.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import org.junit.jupiter.api.Test;

/**
 * Keeps the published wiki (the {@code wiki/} folder) whole and in step with the code and the data files. Settings and
 * their defaults are checked in {@code ControlCoreSettingsTest}.
 */
class WikiTest {

    private static final Path WIKI = Path.of("wiki");
    private static final Path MAIN = Path.of("src/main/java/net/ofatech/multiversaltale");
    /** A link to another wiki page: a bare page name, optionally with an anchor. */
    private static final Pattern PAGE_LINK = Pattern.compile("[]][(]([A-Za-z0-9-]+)(#[^)]*)?[)]");

    private static List<Path> files(Path folder, String ending) throws IOException {
        try (Stream<Path> all = Files.walk(folder)) {
            return all.filter(file -> file.toString().endsWith(ending)).toList();
        }
    }

    private static String page(String name) throws IOException {
        return Files.readString(WIKI.resolve(name + ".md"));
    }

    private static Set<String> found(Pattern pattern, String text) {
        Set<String> all = new TreeSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            all.add(matcher.group(1));
        }
        return all;
    }

    private static List<String> screenRows() throws IOException {
        return Files.readAllLines(Path.of("docs/screens.md")).stream()
                .filter(line -> line.startsWith("| `/"))
                .toList();
    }

    @Test
    void everyLinkLeadsToAPage() throws IOException {
        for (Path file : files(WIKI, ".md")) {
            for (String target : found(PAGE_LINK, Files.readString(file))) {
                assertThat(WIKI.resolve(target + ".md"))
                        .as("%s links to %s", file.getFileName(), target)
                        .exists();
            }
        }
    }

    @Test
    void everyPageIsInTheSidebar() throws IOException {
        Set<String> listed = found(PAGE_LINK, page("_Sidebar"));
        for (Path file : files(WIKI, ".md")) {
            String name = file.getFileName().toString().replace(".md", "");
            if (!name.startsWith("_")) {
                assertThat(listed).as("the sidebar").contains(name);
            }
        }
    }

    /** docs/screens.md is itself checked against the registered commands, in ModRuntimeTest. */
    @Test
    void theScreensAndCommandsPagesNameEveryCommand() throws IOException {
        assertThat(screenRows()).isNotEmpty();
        assertThat(page("Screens").lines()).containsAll(screenRows());
        List<String> listed = page("Commands-And-Permissions")
                .lines()
                .filter(line -> line.startsWith("| `/"))
                .map(line -> line.substring(0, line.indexOf('`', 3)))
                .toList();
        assertThat(listed)
                .containsExactlyInAnyOrderElementsOf(screenRows().stream()
                        .map(line -> line.substring(0, line.indexOf('`', 3)))
                        .toList());
    }

    @Test
    void thePermissionsAreTheOnesInTheCode() throws IOException {
        Pattern literal = Pattern.compile("\"(ofatech\\.multiversaltale\\.[a-z.]+[a-z])\"");
        Set<String> code = new TreeSet<>();
        for (Path source : files(MAIN, ".java")) {
            code.addAll(found(literal, Files.readString(source)));
        }
        Set<String> written = found(
                Pattern.compile("(?m)^\\| `(ofatech\\.multiversaltale\\.[a-z.]+)` \\|"),
                page("Commands-And-Permissions"));
        assertThat(code).hasSizeGreaterThan(3);
        assertThat(written).containsExactlyElementsOf(code);
    }

    @Test
    void thePlacesPageHasTheValuesOfEverySheet() throws IOException {
        Map<String, String> names = new HashMap<>();
        for (String line :
                Files.readAllLines(Path.of("src/main/resources/Server/Languages/en-US/multiversaltale.lang"))) {
            String[] parts = line.split("=", 2);
            if (parts.length == 2) {
                names.put(parts[0].strip(), parts[1].strip());
            }
        }
        String places = page("Places-And-Travel");
        String visit = places.substring(0, places.indexOf("## Facts only"));
        for (Path file : files(Path.of("src/main/resources/sheets"), ".json")) {
            JsonObject sheet = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            String id = file.getFileName().toString().replace(".json", "");
            StringBuilder row = new StringBuilder("| " + names.get("places." + id + ".name") + " |");
            for (String key :
                    List.of("gravity", "pressure", "temperatureMin", "temperatureMax", "sunlight", "dayLength")) {
                boolean known = sheet.has(key) && sheet.getAsJsonObject(key).has("value");
                row.append(' ')
                        .append(known ? sheet.getAsJsonObject(key).get("value").getAsString() : "unknown")
                        .append(" |");
            }
            boolean visitable = !sheet.has("place") || sheet.get("place").getAsBoolean();
            assertThat(visitable ? visit : places.substring(visit.length())).contains(row);
            for (var source : sheet.getAsJsonObject("sources").entrySet()) {
                assertThat(places)
                        .contains(source.getValue().getAsJsonObject().get("url").getAsString());
            }
        }
    }

    @Test
    void everyWeatherKindAndDangerIsOnItsPage() throws Exception {
        String weather = page("Planet-Weather");
        for (var field : PlanetWeather.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                assertThat(weather).contains("`" + field.get(null) + "`");
            }
        }
        List<String> dangers = page("Suits-And-Dangers").lines().toList();
        for (Danger danger : Danger.OURS) {
            String seconds =
                    danger.secondsToFull() == 0 ? "Hytale's breath bar" : String.valueOf((int) danger.secondsToFull());
            assertThat(dangers).anyMatch(line -> line.contains("| `" + danger.id() + "` | " + seconds + " |"));
        }
    }

    @Test
    void everySkyEventWeShipIsOnItsPage() throws IOException {
        String code = Files.readString(MAIN.resolve("application/sky/SkyModule.java"));
        Set<String> events = found(Pattern.compile("eclipse\\(\"([a-z_]+)\""), code);
        events.addAll(found(Pattern.compile("MOD \\+ \"\\.sky\\.([a-z_]+)\""), code));
        assertThat(events).hasSize(4);
        String lang = Files.readString(Path.of("src/main/resources/Server/Languages/en-US/multiversaltale.lang"));
        for (String event : events) {
            Matcher name =
                    Pattern.compile("(?m)^sky\\." + event + " = (.+?)\\s*$").matcher(lang);
            assertThat(name.find()).as(event).isTrue();
            assertThat(page("Sky-And-Seasons")).contains("| " + name.group(1) + " |");
        }
        for (String season : found(Pattern.compile("season\\(\"([a-z]+)\""), code)) {
            assertThat(page("Sky-And-Seasons")).contains(season);
        }
    }

    @Test
    void everyApiEventAndServiceIsOnTheModAuthorsPage() throws IOException {
        String authors = page("For-Mod-Authors");
        Arrays.stream(MultiversalTaleApi.class.getMethods())
                .filter(method -> method.getReturnType().getSimpleName().endsWith("Api")
                        && !Modifier.isStatic(method.getModifiers()))
                .forEach(method -> assertThat(authors).contains("`" + method.getName() + "()`"));
        for (Path file : files(MAIN.resolve("domain/event"), ".java")) {
            String name = file.getFileName().toString().replace(".java", "");
            if (!Set.of("DomainEvent", "Subscription", "ServerStarted").contains(name)) {
                assertThat(authors).contains("`" + name + "`");
            }
        }
    }

    @Test
    void theHomePageSaysWhereTheModStandsAndTheLabIsNeverNamed() throws IOException {
        assertThat(page("Home")).contains("In development. Not released. Not tested in game yet.");
        for (Path file : files(WIKI, ".md")) {
            assertThat(Files.readString(file))
                    .doesNotContainIgnoringCase("alamos")
                    .doesNotContain("LANL");
        }
    }
}
