package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RealmHandsTest {

    /** Hytale sends no block event before these, so they are stopped as they start. */
    @Test
    void everyInteractionThatChangesABlockWithoutAskingIsStopped() {
        List<String> stopped = List.of(
                "PlaceFluidInteraction",
                "RefillContainerInteraction",
                "ChangeBlockInteraction",
                "CycleBlockGroupInteraction",
                "HarvestCropInteraction",
                "FertilizeSoilInteraction",
                "UseWateringCanInteraction",
                "ChangeFarmingStageInteraction",
                "ChangeStateInteraction",
                "CarryBlockInteraction",
                "SpawnPrefabInteraction",
                "PickupItemInteraction");

        assertThat(HytaleRealmHands.CHANGING)
                .extracting(Class::getSimpleName)
                .containsExactlyInAnyOrderElementsOf(stopped);
    }
}
