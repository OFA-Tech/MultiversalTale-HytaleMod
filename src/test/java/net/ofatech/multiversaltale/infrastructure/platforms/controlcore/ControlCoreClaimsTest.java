package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import org.junit.jupiter.api.Test;

class ControlCoreClaimsTest {

    private Optional<ClaimsApi.Problem> problem = Optional.empty();

    @Test
    void theAnswerWithoutTrustIsControlCoresOwnAtTheBlockUnderThePlayer() {
        List<Object> asked = new ArrayList<>();
        ClaimsApi api = (ClaimsApi) Proxy.newProxyInstance(
                ClaimsApi.class.getClassLoader(), new Class<?>[] {ClaimsApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("problem")) {
                        return problem;
                    }
                    asked.add(method.getName() + " " + arguments[1] + " " + arguments[2] + " " + arguments[3]);
                    return !method.getName().equals("mayUse");
                });

        boolean may = ControlCoreClaims.over(api)
                .mayUseWithoutTrust(PlayerId.of(UUID.randomUUID()), new Spot("moon", -0.5, 0, 2.5));

        assertThat(may).isTrue();
        assertThat(asked).containsExactly("mayUseWithoutTrust moon -1 2");
        problem = Optional.of(ClaimsApi.Problem.values()[0]);
        assertThat(ControlCoreClaims.over(api)
                        .mayUseWithoutTrust(PlayerId.of(UUID.randomUUID()), new Spot("moon", 0, 0, 0)))
                .isFalse();
    }

    @Test
    void nobodyMayUseAnythingWhileTheClaimsCannotBeRead() {
        ClaimsApi api = (ClaimsApi) Proxy.newProxyInstance(
                ClaimsApi.class.getClassLoader(),
                new Class<?>[] {ClaimsApi.class},
                (proxy, method, arguments) -> method.getName().equals("problem") ? problem : (Object) true);
        var claims = ControlCoreClaims.over(api);
        PlayerId player = PlayerId.of(UUID.randomUUID());
        Spot spot = new Spot("moon", 0, 0, 0);
        assertThat(claims.mayUse(player, spot)).isTrue();
        for (ClaimsApi.Problem found : ClaimsApi.Problem.values()) {
            problem = Optional.of(found);
            assertThat(claims.mayUse(player, spot)).as(found.name()).isFalse();
        }
    }
}
