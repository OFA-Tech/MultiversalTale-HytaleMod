package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThatCode;

import java.lang.reflect.Proxy;
import net.ofatech.controlcore.api.ControlCoreApi;
import org.junit.jupiter.api.Test;

class ControlCoreTimeKeeperTest {

    @Test
    void anOlderControlCoreWithoutTheCallChangesNothing() {
        ControlCoreApi old = (ControlCoreApi) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {ControlCoreApi.class}, (proxy, method, args) -> {
                    throw new NoSuchMethodError(method.getName());
                });

        assertThatCode(() -> ControlCoreTimeKeeper.over(old).keep("world").close())
                .doesNotThrowAnyException();
    }
}
