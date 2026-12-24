package net.ofatech.multiversaltale.fakes;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.domain.ports.platform.CapabilityBinder;
import net.ofatech.multiversaltale.domain.ports.platform.ModPlatform;

/** Mod platforms that exist only in tests, discovered through the test component index. */
public final class TestModPlatforms {

    public static final String WORKING = "Test:Working";
    public static final String BROKEN = "Test:Broken";

    private TestModPlatforms() {}

    @AutoService(ModPlatform.class)
    public static final class Working implements ModPlatform {

        @Override
        public String modId() {
            return WORKING;
        }

        @Override
        public void bind(CapabilityBinder binder) {
            binder.provide(TestComponents.Motto.class, () -> () -> "Mind the gap");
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
