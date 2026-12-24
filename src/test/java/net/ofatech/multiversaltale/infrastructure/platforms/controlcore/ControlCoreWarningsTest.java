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
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.Stage;
import net.ofatech.multiversaltale.fakes.Lang;
import org.junit.jupiter.api.Test;

class ControlCoreWarningsTest {

    private static final PlayerId ANA = PlayerId.of(UUID.randomUUID());

    private final List<List<Object>> calls = new ArrayList<>();
    private final Map<String, String> portuguese = Lang.read("pt-BR");
    private final ControlCoreWarnings warnings = new ControlCoreWarnings(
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
    void showsEveryWarningInThePlayersLanguage() {
        for (Danger danger : Danger.values()) {
            for (Stage stage : Stage.values()) {
                // No air only ever has a first sign, the breath bar shows the rest.
                if (stage != Stage.NONE && (danger != Danger.AIR || stage == Stage.FIRST_SIGN)) {
                    calls.clear();
                    warnings.show(ANA, danger, stage);

                    assertThat(calls)
                            .singleElement()
                            .satisfies(call -> assertThat(call.get(2))
                                    .as(danger + " " + stage)
                                    .isNotNull()
                                    .isIn(portuguese.values()));
                }
            }
        }
    }

    @Test
    void harmIsRedAndTheEndTakesTheWarningAway() {
        warnings.show(ANA, Danger.COLD, Stage.SOON);
        warnings.show(ANA, Danger.COLD, Stage.HARM);
        warnings.show(ANA, Danger.COLD, Stage.NONE);

        String id = "multiversaltale:COLD";
        assertThat(calls)
                .containsExactly(
                        List.of(
                                "warning",
                                id,
                                portuguese.get("multiversaltale.warnings.cold.soon"),
                                ToastLevel.WARNING,
                                0),
                        List.of(
                                "warning",
                                id,
                                portuguese.get("multiversaltale.warnings.cold.harm"),
                                ToastLevel.ERROR,
                                0),
                        List.of("clearWarning", id));
    }
}
