package net.ofatech.multiversaltale.application.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.ports.platform.CapabilityBinder;
import net.ofatech.multiversaltale.domain.ports.platform.ModPlatform;
import org.junit.jupiter.api.Test;

/** A lookup in the capabilities of a type no mod platform provides is always empty, and nothing says so. */
class CapabilityLookupTest {

    private static final Pattern ANY = Pattern.compile("capabilities\\(\\)");
    private static final Pattern LOOKUP = Pattern.compile("capabilities\\(\\)\\s*\\.find\\(\\s*([\\w.]+)\\.class");

    @Test
    void everyTypeLookedUpInTheCapabilitiesIsProvidedByAModPlatform() throws IOException {
        List<String> provided = new ArrayList<>();
        CapabilityBinder binder = new CapabilityBinder() {
            @Override
            public <T> void provide(Class<T> capability, Supplier<? extends T> factory) {
                provided.add(capability.getSimpleName());
            }

            @Override
            public <T> T service(Class<T> type) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void onRelease(Runnable action) {}
        };
        for (ModPlatform platform : ServiceLoader.load(ModPlatform.class)) {
            if (!platform.getClass().getPackageName().endsWith(".fakes")) {
                platform.bind(binder);
            }
        }

        List<String> wanted = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            files.filter(file -> file.toString().endsWith(".java")).forEach(file -> {
                String code = read(file);
                List<String> found = LOOKUP.matcher(code)
                        .results()
                        .map(match -> match.group(1).substring(match.group(1).lastIndexOf('.') + 1))
                        .toList();
                // Every use has to be a lookup this test can read.
                assertThat(found).as(file.toString()).hasSize((int)
                        ANY.matcher(code).results().count());
                wanted.addAll(found);
            });
        }

        assertThat(wanted).isNotEmpty();
        assertThat(provided).containsAll(wanted);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
