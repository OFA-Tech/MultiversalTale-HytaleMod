package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentRegistry;
import com.hypixel.hytale.component.ComponentRegistryProxy;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.EmptyResourceStorage;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HytaleSkyTest {

    private final ComponentRegistry<EntityStore> registry = new ComponentRegistry<>();
    private final HytaleSky sky = new HytaleSky(new ComponentRegistryProxy<>(new ArrayList<>(), registry));
    // Made in the test, on the thread that uses it.
    private Store<EntityStore> store;

    /** Hytale parks a body whose section does not tick and brings it back later, after a new one was made. */
    @Test
    @SuppressWarnings("unchecked")
    void aBodyThatComesBackAfterItsPlaceWasTakenIsRemoved() throws Exception {
        store = registry.addStore(null, EmptyResourceStorage.get());
        UUID player = UUID.randomUUID();
        Ref<EntityStore> viewer = store.addEntity(registry.newHolder(), AddReason.SPAWN);
        Ref<EntityStore> current = body(player, viewer);
        Ref<EntityStore> cameBack = body(player, viewer);
        ((Map<UUID, Map<String, Ref<EntityStore>>>) field(sky, "entities").get(sky))
                .put(player, new java.util.HashMap<>(Map.of("multiversaltale:mars", current)));

        store.tick(1 / 30f);

        assertThat(current.isValid()).isTrue();
        assertThat(cameBack.isValid()).isFalse();
    }

    @Test
    void bodiesAreDrawnNoFartherThanTheSectionsThatTick() {
        assertThat(HytaleSky.near(384, 376)).isEqualTo(224.0 / 384);
        assertThat(HytaleSky.near(160, 376)).isEqualTo(160.0 / 384);
        assertThat(HytaleSky.near(384, 100)).isEqualTo(1);
    }

    @Test
    void theStarShellCountsAsFarAsItReaches() {
        var at = new net.ofatech.multiversaltale.domain.model.place.Vec(0, 3, 0);
        assertThat(HytaleSky.extent(new net.ofatech.multiversaltale.domain.model.space.OpenSpace.Seen(
                        "multiversaltale:lower_stars", at, 96, 0)))
                .isEqualTo(195);
        assertThat(HytaleSky.extent(new net.ofatech.multiversaltale.domain.model.space.OpenSpace.Seen(
                        "multiversaltale:moon", at, 96, 0)))
                .isEqualTo(3);
    }

    @SuppressWarnings("unchecked")
    private Ref<EntityStore> body(UUID player, Ref<EntityStore> viewer) throws Exception {
        var type = (ComponentType<EntityStore, Component<EntityStore>>)
                field(sky, "drawn").get(sky);
        var constructor = type.getTypeClass().getDeclaredConstructor();
        constructor.setAccessible(true);
        var owner = (Component<EntityStore>) constructor.newInstance();
        field(owner, "player").set(owner, player);
        field(owner, "viewer").set(owner, viewer);
        Holder<EntityStore> holder = registry.newHolder();
        holder.addComponent(type, owner);
        return store.addEntity(holder, AddReason.SPAWN);
    }

    private static Field field(Object of, String name) throws NoSuchFieldException {
        Field field = of.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
