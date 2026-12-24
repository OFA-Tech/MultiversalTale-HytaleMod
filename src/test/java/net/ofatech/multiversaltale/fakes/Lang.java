package net.ofatech.multiversaltale.fakes;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;

/** Our shipped language files, with the keys as the game reads them. */
public final class Lang {

    public static final List<String> LANGUAGES = List.of("en-US", "es-ES", "pt-BR");

    private Lang() {}

    public static Map<String, String> read(String language) {
        String file = "/Server/Languages/" + language + "/multiversaltale.lang";
        Properties lines = new Properties();
        try (var in = new InputStreamReader(Lang.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
            lines.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return lines.stringPropertyNames().stream()
                .collect(Collectors.toMap(key -> "multiversaltale." + key, lines::getProperty));
    }
}
