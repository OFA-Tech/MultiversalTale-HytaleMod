package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
    void aHelixCoreWithoutStandingsApiStillPassesResolve() {
        // An older HelixCore that has no standings yet keeps the rest of the link.
        assertThatCode(() -> resolve("StandingsApi", MAIN, STUBS)).doesNotThrowAnyException();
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

    @Test
    void seasonsAreReadFromHelixCoresCalendar() throws Exception {
        try (var loader = new URLClassLoader(
                new URL[] {MAIN.toUri().toURL(), STUBS.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
            var season = loader.loadClass("net.ofatech.helixcore.domain.model.world.Calendar$Season")
                    .getConstructor(String.class, int.class)
                    .newInstance("Harvest", 12);
            var api = loader.loadClass("net.ofatech.helixcore.api.CalendarApi");
            Object calendar =
                    Proxy.newProxyInstance(loader, new Class<?>[] {api}, (proxy, method, args) -> List.of(season));
            var method = loader.loadClass(HelixCoreCallsTest.class.getPackageName() + ".HelixCoreCalls")
                    .getDeclaredMethod("seasons", Supplier.class);
            method.setAccessible(true);
            Supplier<Object> get = () -> calendar;

            assertThat(method.invoke(null, get)).hasToString("[CalendarSeason[name=Harvest, days=12]]");
        }
    }

    @Test
    void aPlayersCreatureIsAnsweredFor() throws Exception {
        assertThat(answered(answerer -> Optional.of(answerer.of(true, null)))).isTrue();
    }

    @Test
    void aGroupsCreatureIsAnsweredFor() throws Exception {
        assertThat(answered(answerer -> Optional.of(answerer.of(false, "guild"))))
                .isTrue();
    }

    @Test
    void nobodysCreatureIsNot() throws Exception {
        assertThat(answered(answerer -> Optional.empty())).isFalse();
    }

    @Test
    void aHelixCoreWithoutTheCallAnswersForNothing() throws Exception {
        assertThatCode(() -> assertThat(answered(answerer -> {
                            throw new NoSuchMethodError("answererOf");
                        }))
                        .isFalse())
                .doesNotThrowAnyException();
    }

    @Test
    void standingsCallThatThrowsReturnsEmpty() throws Exception {
        URL controlCore = net.ofatech.controlcore.domain.model.PlayerId.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation();
        try (var loader = new URLClassLoader(
                new URL[] {MAIN.toUri().toURL(), STUBS.toUri().toURL(), controlCore},
                ClassLoader.getPlatformClassLoader())) {
            var playerIdClass = loader.loadClass("net.ofatech.multiversaltale.domain.model.PlayerId");
            var standingMethod = loader.loadClass(HelixCoreCallsTest.class.getPackageName() + ".HelixCoreCalls")
                    .getDeclaredMethod("standing", playerIdClass, String.class);
            standingMethod.setAccessible(true);
            var registeredMethod = loader.loadClass(HelixCoreCallsTest.class.getPackageName() + ".HelixCoreCalls")
                    .getDeclaredMethod("registeredStandings");
            registeredMethod.setAccessible(true);

            var playerId = playerIdClass.getConstructor(UUID.class).newInstance(UUID.randomUUID());
            assertThat(standingMethod.invoke(null, playerId, "test:karma")).isEqualTo(Optional.empty());
            assertThat(registeredMethod.invoke(null)).isEqualTo(Optional.empty());
        }
    }

    @ParameterizedTest
    @CsvSource({"test:karma, Optional[-50.0]", "test:other, Optional.empty"})
    void onlyARegisteredStandingIsRead(String registered, String expected) throws Exception {
        URL controlCore = net.ofatech.controlcore.domain.model.PlayerId.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation();
        try (var loader = new URLClassLoader(
                new URL[] {MAIN.toUri().toURL(), STUBS.toUri().toURL(), controlCore},
                ClassLoader.getPlatformClassLoader())) {
            var standing = loader.loadClass("net.ofatech.helixcore.domain.model.progress.Standing")
                    .getConstructor(String.class)
                    .newInstance(registered);
            var api = loader.loadClass("net.ofatech.helixcore.api.StandingsApi");
            Object standings = Proxy.newProxyInstance(
                    loader,
                    new Class<?>[] {api},
                    (proxy, method, args) -> method.getName().equals("of") ? (Object) (-50.0) : List.of(standing));
            var playerId = loader.loadClass("net.ofatech.multiversaltale.domain.model.PlayerId");
            var method = loader.loadClass(HelixCoreCallsTest.class.getPackageName() + ".HelixCoreCalls")
                    .getDeclaredMethod("standing", Supplier.class, playerId, String.class);
            method.setAccessible(true);
            var helix = loader.loadClass("net.ofatech.helixcore.api.HelixCoreApi");
            Object all = Proxy.newProxyInstance(loader, new Class<?>[] {helix}, (proxy, called, args) -> standings);
            Supplier<Object> get = () -> all;

            var player = playerId.getConstructor(UUID.class).newInstance(UUID.randomUUID());
            assertThat(method.invoke(null, get, player, "test:karma")).hasToString(expected);
        }
    }

    private interface Answerers {
        Object of(boolean player, String group);
    }

    /** What our call says about a creature, when HelixCore's answererOf says this. */
    private static boolean answered(Function<Answerers, Object> says) throws Exception {
        URL controlCore = net.ofatech.controlcore.domain.model.PlayerId.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation();
        try (var loader = new URLClassLoader(
                new URL[] {MAIN.toUri().toURL(), STUBS.toUri().toURL(), controlCore},
                ClassLoader.getPlatformClassLoader())) {
            var api = loader.loadClass("net.ofatech.helixcore.api.IndividualsApi");
            var answerer = loader.loadClass("net.ofatech.helixcore.api.IndividualsApi$Answerer")
                    .getDeclaredConstructors()[0];
            answerer.setAccessible(true);
            var playerId =
                    answerer.getParameterTypes()[0].getConstructor(UUID.class).newInstance(UUID.randomUUID());
            Answerers answerers = (player, group) -> {
                try {
                    return answerer.newInstance(player ? playerId : null, group);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            };
            Object individuals = Proxy.newProxyInstance(
                    loader,
                    new Class<?>[] {api},
                    (proxy, method, args) ->
                            method.getName().equals("answererOf") ? says.apply(answerers) : Optional.empty());
            var method = loader.loadClass(HelixCoreCallsTest.class.getPackageName() + ".HelixCoreCalls")
                    .getDeclaredMethod("answeredFor", Supplier.class, UUID.class);
            method.setAccessible(true);
            Supplier<Object> get = () -> individuals;
            return (boolean) method.invoke(null, get, UUID.randomUUID());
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
