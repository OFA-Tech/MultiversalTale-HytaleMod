package net.ofatech.multiversaltale.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

/** A block, environment or picture that Hytale does not have only shows up in the game, so look it up here. */
class ShippedAssetIdsTest {

    private static final Path SERVER = Path.of("src/main/resources/Server");
    private static final Pattern NAMED = Pattern.compile("\"(Solid|Fluid|Environment|Texture)\"\\s*:\\s*\"([^\"]+)\"");

    /** What is ours is checked everywhere; Hytale's only where Hytale is installed. */
    @Test
    void everyIdOurTerrainAndSkiesNameIsHytalesOrOurs() throws IOException {
        Set<String> known = new HashSet<>();
        List<String> named = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SERVER)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json"))
                    .filter(path -> path.toString().contains("HytaleGenerator")
                            || path.toString().contains("Weathers"))
                    .toList()) {
                Matcher found = NAMED.matcher(Files.readString(file));
                while (found.find()) {
                    named.add(found.group(1) + " " + found.group(2));
                }
            }
        }

        try (Stream<Path> files = Files.walk(SERVER.resolve("Weathers"))) {
            files.filter(Files::isRegularFile)
                    .forEach(file ->
                            known.add("Weather " + stem(file.getFileName().toString())));
        }
        // The weathers our sheets name, and those our code names for eclipses and planet weather.
        try (Stream<Path> files =
                Stream.concat(Files.walk(Path.of("src/main/resources/sheets")), Files.walk(Path.of("src/main/java")))) {
            Pattern weather =
                    Pattern.compile("\"weather\": \"([^\"]+)\"|\"((?:Zone\\d|MT)_\\w*(?:Storm|Eclipse|Aurora|Sky))\"");
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                Matcher found = weather.matcher(Files.readString(file));
                while (found.find()) {
                    named.add("Weather " + (found.group(1) != null ? found.group(1) : found.group(2)));
                }
            }
        }

        assertThat(named).anyMatch(id -> id.startsWith("Weather MT_"));
        assertThat(named)
                .filteredOn(id -> id.startsWith("Weather MT_"))
                .allMatch(known::contains, "is one of our weather files");

        assumeTrue(Files.isRegularFile(assets()), "Hytale's asset ids not checked: no Assets.zip at " + assets());
        addHytales(known);
        assertThat(named).allMatch(known::contains, "is in Hytale's assets");
    }

    private static void addHytales(Set<String> known) throws IOException {
        Path assets = assets();
        try (ZipFile zip = new ZipFile(assets.toFile())) {
            zip.stream().forEach(entry -> {
                String name = entry.getName();
                if (name.startsWith("Server/Item/Items/") && name.endsWith(".json")) {
                    known.add("Solid " + stem(name));
                    known.add("Fluid " + stem(name));
                } else if (name.startsWith("Server/Item/Block/Fluids/")) {
                    known.add("Fluid " + stem(name));
                } else if (name.startsWith("Server/Environments/")) {
                    known.add("Environment " + stem(name));
                } else if (name.startsWith("Server/Weathers/")) {
                    known.add("Weather " + stem(name));
                } else if (name.startsWith("Common/")) {
                    known.add("Texture " + name.substring("Common/".length()));
                }
            });
        }
        known.add("Solid Empty");
    }

    private static Path assets() {
        String roaming = System.getenv("APPDATA");
        return Path.of(roaming == null ? "" : roaming, "Hytale/install/release/package/game/latest/Assets.zip");
    }

    private static String stem(String entry) {
        return entry.substring(entry.lastIndexOf('/') + 1, entry.lastIndexOf('.'));
    }
}
