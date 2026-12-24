package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.ofatech.controlcore.api.NotificationsApi;
import net.ofatech.controlcore.domain.model.hud.ToastLevel;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.RoomEnd;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

class ControlCoreRoomWarningsTest {

    private static final PlayerId ANA = PlayerId.of(UUID.randomUUID());

    private final List<List<Object>> calls = new ArrayList<>();
    private final Map<String, String> portuguese = Lang.read("pt-BR");
    private final ControlCoreRoomWarnings warnings = new ControlCoreRoomWarnings(
            (NotificationsApi) Proxy.newProxyInstance(
                    NotificationsApi.class.getClassLoader(),
                    new Class<?>[] {NotificationsApi.class},
                    (proxy, method, arguments) -> {
                        List<Object> call = new ArrayList<>(List.of(method.getName()));
                        call.addAll(Arrays.asList(arguments).subList(1, arguments.length));
                        calls.add(call);
                        return null;
                    }),
            (player, key) -> player.equals(ANA) ? portuguese.get(key) : null);

    @Test
    void countsDownInOneBarAndTakesItAway() {
        warnings.show(ANA, new RoomEnd(true, 8));
        warnings.show(ANA, new RoomEnd(false, 7));
        warnings.hide(ANA);

        String id = "multiversaltale:ROOM";
        assertThat(calls)
                .containsExactly(
                        List.of("warning", id, "A sala está aberta! Ar restante: 8 s", ToastLevel.ERROR, 0),
                        List.of("warning", id, "O gerador de ar parou. Ar restante: 7 s", ToastLevel.ERROR, 0),
                        List.of("clearWarning", id));
    }
}
