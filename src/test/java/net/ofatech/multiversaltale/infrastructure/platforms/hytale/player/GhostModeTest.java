package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class GhostModeTest {

    @Test
    void theModeLeavesNothingInASavedPlayerThatHytaleWouldNotClear() throws IOException {
        JsonObject mode;
        try (Reader reader = new InputStreamReader(
                getClass().getResourceAsStream("/Server/Entity/GameMode/" + HytaleGhosts.MODE + ".json"),
                StandardCharsets.UTF_8)) {
            mode = JsonParser.parseReader(reader).getAsJsonObject();
        }
        // Hytale saves both with the player and does not take them back once the mode's asset is gone.
        assertThat(mode.keySet())
                .doesNotContain("Parent", "OverrideAllInteractions", "InteractionOverrides", "EntityEffectId");
        assertThat(mode.get("Spectator").getAsBoolean()).isTrue();
        assertThat(mode.get("Invulnerable").getAsBoolean()).isTrue();
        assertThat(mode.get("Intangible").getAsBoolean()).isTrue();
        // First person only, as the design says.
        assertThat(mode.get("LockedCameraView").getAsString()).isEqualTo("FirstPerson");
    }
}
