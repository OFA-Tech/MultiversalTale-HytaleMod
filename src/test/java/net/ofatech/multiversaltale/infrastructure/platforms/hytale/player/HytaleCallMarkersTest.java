package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class HytaleCallMarkersTest {

    @Test
    void worldsAlreadyLoadedAndWorldsAddedLaterBothGetTheMarkers() {
        List<Consumer<String>> later = new ArrayList<>();
        List<String> marked = new ArrayList<>();

        HytaleCallMarkers.onEveryWorld(later::add, () -> List.of("default", "moon"), marked::add);
        later.forEach(listener -> listener.accept("new"));

        assertThat(marked).containsExactly("default", "moon", "new");
    }
}
