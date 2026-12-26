package net.ofatech.multiversaltale.infrastructure.platforms.hytale.room;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import org.junit.jupiter.api.Test;

class AirMakerBlockTest {

    private static AirMakerBlock saveAndLoad(AirMakerBlock block) {
        var document = AirMakerBlock.CODEC.encode(block, new ExtraInfo());
        return AirMakerBlock.CODEC.decode(document, new ExtraInfo());
    }

    @Test
    void theOwnerSwitchStateAndTimeLeftSurviveASave() {
        AirMakerBlock block = new AirMakerBlock();
        Optional<PlayerId> owner = Optional.of(PlayerId.of(UUID.randomUUID()));
        SavedRoom room = new SavedRoom(false, true, Optional.of(Instant.parse("2026-12-26T10:15:30Z")));
        block.own(owner);
        block.save(room);

        for (AirMakerBlock found : new AirMakerBlock[] {saveAndLoad(block), (AirMakerBlock) block.clone()}) {
            assertThat(found.owner()).isEqualTo(owner);
            assertThat(found.room()).isEqualTo(room);
        }
    }

    @Test
    void aMachineNobodyOwnsAndNeverFilledSurvivesToo() {
        AirMakerBlock found = saveAndLoad(new AirMakerBlock());

        assertThat(found.owner()).isEmpty();
        assertThat(found.room()).isEqualTo(SavedRoom.NEW);
        assertThat(found.runByMod()).isFalse();
    }
}
