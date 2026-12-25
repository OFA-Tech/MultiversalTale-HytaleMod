package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.UUID;
import net.ofatech.controlcore.api.NotificationsApi;
import net.ofatech.controlcore.domain.model.hud.ToastLevel;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus;
import net.ofatech.multiversaltale.domain.model.space.SuitStatus.Note;
import net.ofatech.multiversaltale.domain.ports.game.SuitDisplay;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

class ControlCoreSuitDisplayTest {

    private static final PlayerId ANA = PlayerId.of(UUID.randomUUID());
    private static final String ID = "multiversaltale:suit";

    private final List<List<Object>> calls = new ArrayList<>();
    private final Map<String, String> english = Lang.read("en-US");
    private final SuitDisplay display = new ControlCoreSuitDisplay(
            (NotificationsApi) Proxy.newProxyInstance(
                    NotificationsApi.class.getClassLoader(),
                    new Class<?>[] {NotificationsApi.class},
                    (proxy, method, arguments) -> {
                        List<Object> call = new ArrayList<>(List.of(method.getName()));
                        call.addAll(Arrays.asList(arguments).subList(1, arguments.length));
                        calls.add(call);
                        return null;
                    }),
            (player, key) -> english.get(key));

    @Test
    void showsOnlyWhatIsKnown() {
        display.show(ANA, new SuitStatus(Note.NONE, 84, OptionalDouble.of(3.5), OptionalInt.of(40)));
        display.show(ANA, new SuitStatus(Note.VERY_LOW, 10, OptionalDouble.empty(), OptionalInt.empty()));
        display.hide(ANA);

        assertThat(calls)
                .containsExactly(
                        List.of(
                                "warning",
                                ID,
                                "Gas 84% | 3.5 blocks/s | 40 blocks from your last foothold",
                                ToastLevel.INFO,
                                0),
                        List.of("warning", ID, "Suit gas almost empty | Gas 10%", ToastLevel.ERROR, 0),
                        List.of("clearWarning", ID));
    }

    @Test
    void theBodyInTheWayIsNamedInTheText() {
        display.show(
                ANA,
                new SuitStatus(
                        Note.IN_THE_WAY,
                        80,
                        OptionalDouble.empty(),
                        OptionalInt.empty(),
                        Optional.of("multiversaltale.places.moon.name")));

        assertThat(calls.getFirst().get(2))
                .isEqualTo(english.get("multiversaltale.places.moon.name")
                        + " is in the way. Go around it first | Gas 80%");
    }

    @Test
    void everyNoteAndRefusalHasAText() {
        for (Note note : Note.values()) {
            if (note != Note.NONE) {
                assertThat(english)
                        .containsKey("multiversaltale.suit.note." + note.name().toLowerCase());
            }
        }
        for (SuitDisplay.Refusal why : SuitDisplay.Refusal.values()) {
            display.refuse(ANA, why);
        }
        assertThat(calls)
                .hasSize(SuitDisplay.Refusal.values().length)
                .allSatisfy(call -> assertThat(call.get(2)).isIn(english.values()));
    }
}
