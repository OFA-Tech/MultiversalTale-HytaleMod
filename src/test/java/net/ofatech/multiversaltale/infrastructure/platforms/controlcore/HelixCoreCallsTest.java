package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class HelixCoreCallsTest {

    private static final Path MAIN = Path.of("build/classes/java/main");
    private static final Path STUBS = Path.of("build/classes/java/stubs");

    @Test
    void everythingWeCallIsFoundBeforeTheLinkDoesAnything() {
        assertThatCode(() -> resolve("", MAIN, STUBS)).doesNotThrowAnyException();
    }

    @Test
    void aHelixCoreThatLacksItIsALinkageError() {
        // As an older HelixCore that has no calendar yet.
        assertThatThrownBy(() -> resolve("CalendarApi", MAIN, STUBS))
                .isInstanceOf(InvocationTargetException.class)
                .hasCauseInstanceOf(LinkageError.class);
    }

    @Test
    void theirSeasonsBecomeOursWithNameAndDaysInTheirOrder() throws Exception {
        try (var loader = new URLClassLoader(
                new URL[] {MAIN.toUri().toURL(), STUBS.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
            var season = loader.loadClass("net.ofatech.helixcore.domain.model.world.Calendar$Season")
                    .getConstructor(String.class, int.class);
            var ours = loader.loadClass(HelixCoreCallsTest.class.getPackageName() + ".HelixCoreCalls")
                    .getDeclaredMethod("ours", List.class);
            ours.setAccessible(true);

            Object seasons =
                    ours.invoke(null, List.of(season.newInstance("Harvest", 12), season.newInstance("Long Night", 3)));

            assertThat(seasons)
                    .hasToString("[CalendarSeason[name=Harvest, days=12], CalendarSeason[name=Long Night, days=3]]");
        }
    }

    /** In a loader of its own, so that the other tests stay without HelixCore. */
    private static void resolve(String lacking, Path... folders) throws Exception {
        URL[] urls = new URL[folders.length];
        for (int i = 0; i < folders.length; i++) {
            urls[i] = folders[i].toUri().toURL();
        }
        try (var loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader()) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.endsWith("." + lacking)) {
                    throw new ClassNotFoundException(name);
                }
                return super.findClass(name);
            }
        }) {
            var method = loader.loadClass(HelixCoreCallsTest.class.getPackageName() + ".HelixCoreCalls")
                    .getDeclaredMethod("resolve");
            method.setAccessible(true);
            method.invoke(null);
        }
    }
}
