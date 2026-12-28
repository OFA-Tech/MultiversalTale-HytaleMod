package net.ofatech.multiversaltale.fakes;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.ofatech.controlcore.api.Setting;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.infrastructure.platforms.controlcore.ControlCoreSettings;

/** Builds the real ControlCoreSettings over a fake SettingsApi, so a test can change a saved value and
 *  watch the real module that reads the getter behave differently. */
public final class RealPlaceSettings {
    public final Map<String, Object> stored = new HashMap<>();
    public final PlaceSettings settings;

    public RealPlaceSettings() {
        this.settings = new ControlCoreSettings(api());
    }

    private SettingsApi api() {
        return fake(SettingsApi.class, (method, arguments) -> switch (method) {
            case "register" -> {
                SettingDefinition<?> definition = (SettingDefinition<?>) arguments[0];
                yield Result.success(handle(definition));
            }
            case "setModName" -> null;
            default -> throw new UnsupportedOperationException(method);
        });
    }

    @SuppressWarnings("unchecked")
    private <T> Setting<T> handle(SettingDefinition<?> definition) {
        return (Setting<T>) fake(Setting.class, (m, a) -> switch (m) {
            case "get" ->
                (T) stored.getOrDefault(
                        definition.id().toString() + (a == null || a.length == 0 ? "" : "@" + a[0]),
                        definition.defaultValue());
            case "onChange" -> {
                Consumer<Object> listener = (Consumer<Object>) a[0];
                yield (Subscription) () -> {};
            }
            default -> throw new UnsupportedOperationException(m);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(
                type.getClassLoader(),
                new Class<?>[] {type},
                (proxy, method, arguments) -> answer.to(method.getName(), arguments));
    }

    private interface Answer {
        Object to(String method, Object[] arguments);
    }
}
