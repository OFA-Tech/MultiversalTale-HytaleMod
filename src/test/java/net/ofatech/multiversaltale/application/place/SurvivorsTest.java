package net.ofatech.multiversaltale.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.FakePlayerData;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class SurvivorsTest {

    @Test
    void theSavedSurvivorWaitChangesTheMinutesLeft() {
        FakePlayerData data = new FakePlayerData();
        PlayerId p = PlayerId.of(UUID.randomUUID());
        data.put(p, "space.waited", "60");

        RealPlaceSettings ten = new RealPlaceSettings(); // default survivor-wait: 10 minutes
        assertThat(minutesLeft(ten.settings, data, p)).hasValue(9);

        RealPlaceSettings one = new RealPlaceSettings();
        one.stored.put("multiversaltale:survivor-wait", 1);
        assertThat(minutesLeft(one.settings, data, p)).isEqualTo(OptionalInt.of(0));
    }

    private OptionalInt minutesLeft(PlaceSettings settings, FakePlayerData data, PlayerId player) {
        Bodies bodies = new Bodies() {
            @Override
            public void everySecond(Consumer<LivingBody> turn) {}
        };
        Survivors survivors =
                new Survivors(bodies, Places.withoutOwners(() -> new PlaceCatalog(List.of(), List.of())), null, data);
        Capabilities capabilities = new Capabilities() {
            @Override
            public <T> Optional<T> find(Class<T> capability) {
                return capability == PlaceSettings.class ? Optional.of(capability.cast(settings)) : Optional.empty();
            }
        };
        survivors.start(new ModuleContext(capabilities, null, new DomainEventBus(new RecordingLog()), null, null));
        return survivors.minutesLeft(player);
    }
}
