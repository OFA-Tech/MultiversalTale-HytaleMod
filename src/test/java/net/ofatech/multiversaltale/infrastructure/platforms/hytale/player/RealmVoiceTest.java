package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RealmVoiceTest {

    @Test
    void aServerWithoutVoiceHasNoVoiceToKeepApart() {
        assertThat(HytaleRealmViews.keepVoiceApart(null, frame -> {})).isEmpty();
    }
}
