package net.ofatech.hytaletemplate.fakes;

import com.google.auto.service.AutoService;
import net.ofatech.hytaletemplate.domain.ports.capability.Placeholders;
import net.ofatech.hytaletemplate.domain.ports.platform.CapabilityBinder;
import net.ofatech.hytaletemplate.domain.ports.platform.ModPlatform;

/** Mod platforms that exist only in tests, discovered through the test component index. */
public final class TestModPlatforms {

    public static final String WORKING = "Test:Placeholders";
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
            binder.provide(Placeholders.class, () -> (player, text) -> text.replace("%server%", "TestServer"));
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
