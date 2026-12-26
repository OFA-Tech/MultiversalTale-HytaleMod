package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.ofatech.controlcore.api.Answers;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.api.SessionsApi;
import net.ofatech.multiversaltale.api.CanMove;
import net.ofatech.multiversaltale.api.GroupSource;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import org.junit.jupiter.api.Test;

class ControlCoreSmallLinksTest {

    private final PlayerId ana = PlayerId.of(UUID.randomUUID());
    private final PlayerId bia = PlayerId.of(UUID.randomUUID());
    private final PlayerId cid = PlayerId.of(UUID.randomUUID());

    @Test
    void aFightIsWhatControlCoreSaysAboutThatPlayer() {
        SessionsApi sessions = proxy(
                SessionsApi.class,
                (method, arguments) -> method.equals("inCombat")
                        && arguments[0].equals(net.ofatech.controlcore.domain.model.PlayerId.of(ana.value())));

        assertThat(ControlCoreCombat.of(sessions).fighting(ana)).isTrue();
        assertThat(ControlCoreCombat.of(sessions).fighting(bia)).isFalse();
    }

    @Test
    void theMembersOfEveryModsGroupsAreTakenTogetherOnce() {
        GroupSource clans = player -> Set.of(ana, bia);
        GroupSource crews = player -> Set.of(bia, cid);

        assertThat(ControlCoreGroups.of(links(clans, crews)).membersWith(ana)).containsExactlyInAnyOrder(ana, bia, cid);
        assertThat(ControlCoreGroups.of(links()).membersWith(ana)).isEmpty();
    }

    @Test
    void oneModThatSaysTheyCanMoveIsEnough() {
        CanMove no = player -> false;
        CanMove yes = player -> true;

        assertThat(ControlCoreOtherMovement.of(links(no, yes)).canMove(ana)).isTrue();
        assertThat(ControlCoreOtherMovement.of(links(no)).canMove(ana)).isFalse();
        assertThat(ControlCoreOtherMovement.of(links()).canMove(ana)).isFalse();
    }

    @SuppressWarnings("unchecked")
    private static LinksApi links(Object... offered) {
        return proxy(LinksApi.class, (method, arguments) -> {
            Function<Object, Object> question = (Function<Object, Object>) arguments[1];
            List<Object> answers = new ArrayList<>();
            for (Object one : offered) {
                answers.add(question.apply(one));
            }
            return new Answers<>(answers, List.of());
        });
    }

    private interface Calls {
        Object answer(String method, Object[] arguments);
    }

    private static <T> T proxy(Class<T> type, Calls calls) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (self, method, arguments) -> calls.answer(method.getName(), arguments)));
    }
}
