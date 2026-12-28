package net.ofatech.multiversaltale;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The client refuses to load a page whose text key has anything else, and the server never reads .ui files. */
class UiTextKeyTest {

    private static final Pattern KEY = Pattern.compile("%([^;,()\\s\"]+)");

    @Test
    void everyTextKeyOfAPageHasOnlyLettersDigitsAndDots() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources"))) {
            List<String> keys = files.filter(file -> file.toString().endsWith(".ui"))
                    .flatMap(file ->
                            KEY.matcher(read(file)).results().map(found -> file.getFileName() + " " + found.group(1)))
                    .toList();

            assertThat(keys).isNotEmpty().allMatch(key -> key.matches("\\S+ [A-Za-z0-9.]+"));
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
