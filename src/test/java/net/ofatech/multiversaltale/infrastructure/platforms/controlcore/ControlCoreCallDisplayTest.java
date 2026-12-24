package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import net.ofatech.controlcore.api.NotificationsApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.place.Fact;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.space.EmergencyCall;
import net.ofatech.multiversaltale.fakes.FakePlayers;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

class ControlCoreCallDisplayTest {

    private final List<Object> texts = new ArrayList<>();
    private final FakePlayers players = new FakePlayers();
    private final Map<String, String> english = Lang.read("en-US");
    private final ControlCoreCallDisplay display = new ControlCoreCallDisplay(
            (NotificationsApi) Proxy.newProxyInstance(
                    NotificationsApi.class.getClassLoader(),
                    new Class<?>[] {NotificationsApi.class},
                    (proxy, method, arguments) -> {
                        texts.add(method.getName() + ": "
                                + arguments[method.getName().equals("toast") ? 2 : 1]);
                        return null;
                    }),
            players,
            (player, key) -> english.getOrDefault(key, key));

    private static PlaceSheet place(String name) {
        Fact<Double> unknown = new Fact.Unknown<>("?");
        return new PlaceSheet(
                "test:dark_space",
                name,
                "none",
                "weather",
                unknown,
                unknown,
                new Fact.Unknown<>("?"),
                unknown,
                unknown,
                unknown,
                unknown,
                unknown,
                true,
                List.of());
    }

    @Test
    void saysWhoWhereHowFastAndHowMuchGas() {
        PlayerInfo ana = players.join("Ana {gas}");
        PlayerId friend = PlayerId.of(UUID.randomUUID());
        Spot at = new Spot("test_space", 10.6, -3.2, 7);

        display.received(
                friend,
                new EmergencyCall(
                        ana.id(), place("multiversaltale.places.open_space.name"), at, OptionalInt.of(40), 2.54));
        display.received(friend, new EmergencyCall(ana.id(), place("test.no_such_key"), at, OptionalInt.empty(), 0));

        String withGas = "Ana {gas} needs help! Open Space, 10 -4 7, drifting at 2.5 blocks/s. Gas 40%";
        String without = "Ana {gas} needs help! dark space, 10 -4 7, drifting at 0.0 blocks/s. No suit";
        assertThat(texts)
                .containsExactly(
                        "message: " + withGas, "toast: " + withGas, "message: " + without, "toast: " + without);
    }
}
