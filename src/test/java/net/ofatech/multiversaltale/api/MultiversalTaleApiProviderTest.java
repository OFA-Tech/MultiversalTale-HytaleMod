package net.ofatech.multiversaltale.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;

class MultiversalTaleApiProviderTest {

    @Test
    void providerHoldsTheApiOnlyWhileRegistered() {
        MultiversalTaleApi api = (MultiversalTaleApi) Proxy.newProxyInstance(
                MultiversalTaleApi.class.getClassLoader(),
                new Class<?>[] {MultiversalTaleApi.class},
                (proxy, method, args) -> null);

        assertThat(MultiversalTaleApiProvider.find()).isEmpty();
        assertThatThrownBy(MultiversalTaleApiProvider::get).isInstanceOf(IllegalStateException.class);

        MultiversalTaleApiProvider.register(api);
        assertThat(MultiversalTaleApiProvider.find().orElseThrow()).isSameAs(api);
        assertThat(MultiversalTaleApiProvider.get()).isSameAs(api);

        assertThatThrownBy(() -> MultiversalTaleApiProvider.register(api)).isInstanceOf(IllegalStateException.class);

        MultiversalTaleApiProvider.unregister(api);
        assertThat(MultiversalTaleApiProvider.find()).isEmpty();
        assertThatThrownBy(MultiversalTaleApiProvider::get).isInstanceOf(IllegalStateException.class);
    }
}
