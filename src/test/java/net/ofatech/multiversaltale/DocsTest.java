package net.ofatech.multiversaltale;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** What the repository's texts promise about the code and the sheets. */
class DocsTest {

    private static final Path API = Path.of("src/main/java/net/ofatech/multiversaltale/api");

    @Test
    void everyApiTypeIsInTheHeaderTableOfTheApiDoc() throws IOException {
        List<String> typesInTable = new ArrayList<>();
        boolean inTable = false;
        for (String line : Files.readAllLines(Path.of("docs/api.md"))) {
            if (line.startsWith("| Type |")) {
                inTable = true;
            } else if (inTable && !line.startsWith("|")) {
                break;
            } else if (inTable) {
                Matcher type = Pattern.compile("^\\| `(\\w+)` \\|").matcher(line);
                if (type.find()) {
                    typesInTable.add(type.group(1));
                }
            }
        }
        List<String> offered = new ArrayList<>();
        try (Stream<Path> files = Files.list(API)) {
            files.map(file -> file.getFileName().toString().replace(".java", ""))
                    .filter(name -> name.endsWith("Api") || name.equals("MultiversalTaleEvents"))
                    .forEach(offered::add);
        }

        assertThat(offered).hasSizeGreaterThan(10);
        assertThat(typesInTable).containsAll(offered);
    }

    @Test
    void theEntryPointRowNamesEveryMethodOfMultiversalTaleApi() throws IOException {
        String source = Files.readString(API.resolve("MultiversalTaleApi.java"));
        String row = Files.readAllLines(Path.of("docs/api.md")).stream()
                .filter(line -> line.startsWith("| `MultiversalTaleApi` |"))
                .findFirst()
                .orElseThrow();
        TreeSet<String> methods = new TreeSet<>();
        Matcher method = Pattern.compile("(?m)^    (?:static |default )?[\\w<>]+ (\\w+)\\(\\)")
                .matcher(source);
        while (method.find()) {
            methods.add(method.group(1));
        }

        assertThat(methods).contains("get", "find", "apiVersion", "events", "ghosts");
        assertThat(methods).allSatisfy(name -> assertThat(row).contains("`" + name + "()`"));
    }

    @Test
    void everyNasaHostTheSheetsCiteIsCreditedInTheReadme() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        TreeSet<String> hosts = new TreeSet<>();
        try (Stream<Path> sheets = Files.list(Path.of("src/main/resources/sheets"))) {
            for (Path sheet :
                    sheets.filter(file -> file.toString().endsWith(".json")).toList()) {
                Matcher url = Pattern.compile("https?://[^\"\\s)]+").matcher(Files.readString(sheet));
                while (url.find()) {
                    hosts.add(URI.create(url.group()).getHost());
                }
            }
        }

        assertThat(hosts).hasSizeGreaterThan(2);
        assertThat(hosts).allSatisfy(host -> assertThat(readme).contains(host));
    }
}
