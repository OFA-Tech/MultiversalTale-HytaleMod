package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.ofatech.controlcore.api.Setting;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingScope;
import net.ofatech.controlcore.domain.result.Result;
import org.junit.jupiter.api.Test;

class ControlCoreSettingsTest {

    private final List<SettingDefinition<?>> registered = new ArrayList<>();
    private final List<Consumer<?>> listeners = new ArrayList<>();
    private final AtomicBoolean stored = new AtomicBoolean();
    private final ControlCoreSettings settings = new ControlCoreSettings(api());

    @Test
    void theAirDangerIsAServerSettingThatShipsOff() {
        assertThat(registered).singleElement().satisfies(setting -> {
            assertThat(setting.id()).hasToString("multiversaltale:air-danger");
            assertThat(setting.scope()).isEqualTo(SettingScope.SERVER);
            assertThat(setting.defaultValue()).isEqualTo(false);
        });
    }

    @Test
    void readsTheValueEachTime() {
        assertThat(settings.airDanger()).isFalse();
        stored.set(true);
        assertThat(settings.airDanger()).isTrue();
    }

    @Test
    void tellsAboutChangesUntilClosed() {
        AtomicBoolean told = new AtomicBoolean();

        var subscription = settings.onAirDangerChange(() -> told.set(true));
        listeners.getFirst().accept(null);
        subscription.close();

        assertThat(told).isTrue();
        assertThat(listeners).isEmpty();
    }

    private SettingsApi api() {
        Setting<?> handle = fake(Setting.class, (method, arguments) -> switch (method) {
            case "get" -> stored.get();
            case "onChange" -> {
                Consumer<?> listener = (Consumer<?>) arguments[0];
                listeners.add(listener);
                yield (Subscription) () -> listeners.remove(listener);
            }
            default -> throw new UnsupportedOperationException(method);
        });
        return fake(SettingsApi.class, (method, arguments) -> switch (method) {
            case "register" -> {
                registered.add((SettingDefinition<?>) arguments[0]);
                yield Result.success(handle);
            }
            case "setModName" -> null;
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private static <T> T fake(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (proxy, method, arguments) -> answer.to(method.getName(), arguments)));
    }

    private interface Answer {
        Object to(String method, Object[] arguments);
    }
}
