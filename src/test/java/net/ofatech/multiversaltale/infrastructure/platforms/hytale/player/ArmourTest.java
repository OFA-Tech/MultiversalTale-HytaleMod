package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

class ArmourTest {

    @Test
    void armourDoesNotLowerADanger() throws IOException {
        String roaming = System.getenv("APPDATA");
        Path assets = Path.of(roaming == null ? "" : roaming, "Hytale/install/release/package/game/latest/Assets.zip");
        assumeTrue(Files.isRegularFile(assets), "not checked: no Assets.zip at " + assets);

        try (ZipFile zip = new ZipFile(assets.toFile())) {
            var entry = zip.getEntry("Server/Entity/Damage/" + HytaleBodies.UNARMOURED + ".json");
            String cause = new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
            var bypass = JsonParser.parseString(cause.replace("\uFEFF", ""))
                    .getAsJsonObject()
                    .get("BypassResistances");

            assertThat(bypass != null && bypass.getAsBoolean()).isTrue();
        }
    }
}
