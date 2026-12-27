package net.ofatech.multiversaltale.fakes;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.game.MenuPage;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;
import net.ofatech.multiversaltale.domain.ports.platform.CapabilityBinder;
import net.ofatech.multiversaltale.domain.ports.platform.ModPlatform;

/** Mod platforms that exist only in tests, discovered through the test component index. */
public final class TestModPlatforms {

    public static final String WORKING = "Test:Working";
    public static final String BROKEN = "Test:Broken";
    public static final String SETTINGS = "Test:Settings";
    public static final String CLAIMS = "Test:Claims";

    private TestModPlatforms() {}

    /** What the working platform does when it is released, and whether the release after it still ran. */
    public static Runnable releasing = () -> {};

    public static boolean releasedAfter;

    @AutoService(ModPlatform.class)
    public static final class Working implements ModPlatform {

        @Override
        public String modId() {
            return WORKING;
        }

        @Override
        public void bind(CapabilityBinder binder) {
            binder.provide(TestComponents.Motto.class, () -> () -> "Mind the gap");
            releasedAfter = false;
            // Releases run last first.
            binder.onRelease(() -> releasedAfter = true);
            binder.onRelease(() -> releasing.run());
        }
    }

    /** Keeps the way back, as ControlCore does. */
    @AutoService(ModPlatform.class)
    public static final class Returns implements ModPlatform {

        @Override
        public String modId() {
            return "Test:Returns";
        }

        @Override
        public void bind(CapabilityBinder binder) {
            binder.provide(
                    net.ofatech.multiversaltale.domain.ports.place.ReturnStore.class,
                    () -> new net.ofatech.multiversaltale.domain.ports.place.ReturnStore() {
                        @Override
                        public java.util.Optional<net.ofatech.multiversaltale.domain.model.place.Spot> find(
                                net.ofatech.multiversaltale.domain.model.PlayerId player) {
                            return java.util.Optional.empty();
                        }

                        @Override
                        public boolean save(
                                net.ofatech.multiversaltale.domain.model.PlayerId player,
                                net.ofatech.multiversaltale.domain.model.place.Spot point) {
                            return true;
                        }

                        @Override
                        public void erase(net.ofatech.multiversaltale.domain.model.PlayerId player) {}
                    });
        }
    }

    /** As ControlCore does: gives the settings, which some modules wait for. */
    @AutoService(ModPlatform.class)
    public static final class Settings implements ModPlatform {

        /** What was handed out last, so that a test can look into it. */
        public static FakeSkyTables tables;

        public static FakeMenuPage menuPage;

        @Override
        public String modId() {
            return SETTINGS;
        }

        @Override
        public void bind(CapabilityBinder binder) {
            binder.provide(PlaceSettings.class, FakePlaceSettings::new);
            tables = null;
            menuPage = new FakeMenuPage();
            binder.provide(MenuPage.class, () -> menuPage);
            binder.provide(SkyTables.class, () -> tables = new FakeSkyTables());
        }
    }

    /** As ControlCore does: gives the station and launch base claims, but only at start. */
    @AutoService(ModPlatform.class)
    public static final class Claims implements ModPlatform {

        /** Set by the test before start; read when a capability is first needed. */
        public static StationClaims stationClaims;

        public static LaunchBaseClaims launchBaseClaims;

        @Override
        public String modId() {
            return CLAIMS;
        }

        @Override
        public void bind(CapabilityBinder binder) {
            binder.provide(StationClaims.class, () -> stationClaims);
            binder.provide(LaunchBaseClaims.class, () -> launchBaseClaims);
        }
    }

    public static final String ODD = "Test:Odd";

    /** Where the odd platform throws an error that is neither a linkage nor a runtime one: "id", "bind" or nowhere. */
    public static String oddThrowsIn = "";

    @AutoService(ModPlatform.class)
    public static final class Odd implements ModPlatform {

        @Override
        public String modId() {
            if (oddThrowsIn.equals("id")) {
                throw new AssertionError("id");
            }
            return ODD;
        }

        @Override
        public void bind(CapabilityBinder binder) {
            if (oddThrowsIn.equals("bind")) {
                throw new AssertionError("bind");
            }
        }
    }

    @AutoService(ModPlatform.class)
    public static final class Broken implements ModPlatform {

        @Override
        public String modId() {
            return BROKEN;
        }

        @Override
        public void bind(CapabilityBinder binder) {
            throw new NoClassDefFoundError("at/example/MissingApi");
        }
    }
}
