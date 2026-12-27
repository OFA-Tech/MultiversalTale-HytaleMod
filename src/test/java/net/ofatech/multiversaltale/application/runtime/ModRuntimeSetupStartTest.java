package net.ofatech.multiversaltale.application.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.platform.PortBinder;
import net.ofatech.multiversaltale.fakes.FakePlatform;
import net.ofatech.multiversaltale.fakes.TestModPlatforms;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Runs the real ModRuntime setup() then start() with a platform that binds at setup ONLY what
 * HytalePlatform binds, and offers ControlCore ports (StationClaims, LaunchBaseClaims) only at
 * start, through a test ModPlatform, as production does.
 */
class ModRuntimeSetupStartTest {

    private static final Path HYTALE_PLATFORM =
            Path.of("src/main/java/net/ofatech/multiversaltale/infrastructure/platforms/hytale/HytalePlatform.java");

    private final FakePlatform platform = new FakePlatform();
    private final ModRuntime runtime = new ModRuntime(platform, ModRuntimeSetupStartTest.class.getClassLoader());

    @AfterEach
    void shutDown() {
        runtime.shutdown();
        TestModPlatforms.Claims.stationClaims = null;
        TestModPlatforms.Claims.launchBaseClaims = null;
    }

    /** FakePlatform must bind at setup only what HytalePlatform binds, so a new port cannot hide
     *  the same "Nothing provides" fault by being bound early in the fake. */
    @Test
    void fakePlatformBindsOnlyWhatHytalePlatformBindsAtSetup() throws IOException {
        String source = Files.readString(HYTALE_PLATFORM);
        List<String> hytale = boundClasses(source);

        RecordingBinder binder = new RecordingBinder();
        platform.bind(binder);
        List<String> fake = binder.bound;

        List<String> extra = new ArrayList<>();
        for (String port : fake) {
            if (!hytale.contains(port)) {
                extra.add(port);
            }
        }
        assertThat(extra)
                .describedAs(
                        "FakePlatform.bind() registers ports that HytalePlatform does not bind at setup: %s", extra)
                .isEmpty();
    }

    /** After the fix, without any claims provider, setup() and start() both succeed. */
    @Test
    void setupAndStartSucceedWithoutClaims() {
        runtime.setup();
        runtime.start();

        assertThat(platform.log.contains("Set up on Fake")).isTrue();
        assertThat(platform.log.lines).noneMatch(line -> line.contains("Could not set up"));
        assertThat(platform.log.lines).noneMatch(line -> line.contains("Failed to"));
    }

    /** With a test ModPlatform offering the claims at start, setup() and start() both run and
     *  every discovered component type is constructed: FeatureModule, ModCommand, ModEventHandler,
     *  ModTask, and the API service. */
    @Test
    void setupAndStartWithClaimsOfferedAtStart() {
        platform.mods.loaded.add(TestModPlatforms.CLAIMS);
        TestModPlatforms.Claims.stationClaims = new StationClaims() {
            @Override
            public boolean working() {
                return true;
            }

            @Override
            public Optional<String> create(String name, String world, int blockX, int blockZ) {
                return Optional.of("claim-" + name);
            }

            @Override
            public Optional<String> find(String name, String world, int blockX, int blockZ) {
                return Optional.empty();
            }

            @Override
            public boolean keep(Station station) {
                return true;
            }

            @Override
            public boolean release(String claimId) {
                return true;
            }
        };
        TestModPlatforms.Claims.launchBaseClaims = new LaunchBaseClaims() {
            @Override
            public Optional<String> create(String name, String world, Collection<Cell> cells) {
                return Optional.of("claim-" + name);
            }

            @Override
            public Optional<String> find(String name, String world) {
                return Optional.empty();
            }

            @Override
            public boolean release(String claimId) {
                return true;
            }
        };

        runtime.setup();
        runtime.start();

        assertThat(platform.commands.commands).containsKey("test-wave");
        assertThat(platform.connectedPublisher).isNotNull();
        assertThat(platform.log.contains("Set up on Fake")).isTrue();
        assertThat(platform.log.contains("Integrated with Test:Claims")).isTrue();
        assertThat(platform.log.lines).noneMatch(line -> line.contains("Integration with Test:Claims failed"));
        assertThat(platform.log.lines).noneMatch(line -> line.contains("Failed to"));
        assertThat(MultiversalTaleApi.find()).isNotEmpty();
    }

    private static List<String> boundClasses(String source) {
        List<String> classes = new ArrayList<>();
        Pattern bind = Pattern.compile("binder\\.bind\\(\\s*([A-Za-z0-9_.<>]+)\\s*\\.class");
        Matcher matcher = bind.matcher(source);
        while (matcher.find()) {
            String name = matcher.group(1);
            int dot = name.lastIndexOf('.');
            classes.add(dot >= 0 ? name.substring(dot + 1) : name);
        }
        return classes;
    }

    /** Records every class a platform binds, so the test can compare it against HytalePlatform. */
    private static final class RecordingBinder implements PortBinder {
        private final List<String> bound = new ArrayList<>();

        @Override
        public <T> void bind(Class<T> port, T implementation) {
            bound.add(port.getSimpleName());
        }
    }
}
