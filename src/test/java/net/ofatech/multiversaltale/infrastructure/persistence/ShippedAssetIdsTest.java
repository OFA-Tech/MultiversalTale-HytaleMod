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

    @Test
    void everyIdOurTerrainAndSkiesNameIsHytalesOrOurs() throws IOException {
        Path assets = assets();
        assumeTrue(Files.isRegularFile(assets), "asset ids not checked: no Assets.zip at " + assets);

        Set<String> known = new HashSet<>();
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
                } else if (name.startsWith("Common/")) {
                    known.add("Texture " + name.substring("Common/".length()));
                }
            });
        }
        known.add("Solid Empty");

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

        assertThat(named).isNotEmpty();
        assertThat(named).allMatch(known::contains, "is in Hytale's assets");
    }

    private static Path assets() {
        String roaming = System.getenv("APPDATA");
        return Path.of(roaming == null ? "" : roaming, "Hytale/install/release/package/game/latest/Assets.zip");
    }

    private static String stem(String entry) {
        return entry.substring(entry.lastIndexOf('/') + 1, entry.length() - ".json".length());
    }
}
