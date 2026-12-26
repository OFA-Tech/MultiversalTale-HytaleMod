package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GhostModeTest {

    @Test
    void aGhostsChatReachesOnlyGhostsAndTheLivingsReachesEveryone() {
        UUID ghost = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID living = UUID.randomUUID();
        List<UUID> all = List.of(ghost, other, living);

        assertThat(HytaleGhosts.hearers(Set.of(ghost, other), ghost, all, id -> id))
                .containsExactly(ghost, other);
        assertThat(HytaleGhosts.hearers(Set.of(ghost, other), living, all, id -> id))
                .containsExactlyElementsOf(all);
    }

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
        // The living do not hear them on voice.
        assertThat(mode.get("VoiceChannel").getAsString()).isEqualTo("Spectator");
        // First person only, as the design says.
        assertThat(mode.get("LockedCameraView").getAsString()).isEqualTo("FirstPerson");
    }
}
