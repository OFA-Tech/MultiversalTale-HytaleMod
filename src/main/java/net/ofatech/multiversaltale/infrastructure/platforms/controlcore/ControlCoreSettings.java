package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.Setting;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingType;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;

/** Our settings in ControlCore's registry, so they show in its panel and commands. */
public final class ControlCoreSettings implements PlaceSettings {

    private static final String MOD = "multiversaltale";

    private final Setting<Boolean> airDanger;

    public ControlCoreSettings(SettingsApi settings) {
        settings.setModName(MOD, "MultiversalTale");
        airDanger = settings.register(SettingDefinition.server(MOD, "air-danger", SettingType.bool(), false)
                        .named("Danger: no air")
                        .describedAs("Players choke in places without breathable air. There is no suit yet.")
                        .inCategory("Places"))
                .value();
    }

    static PlaceSettings connect() {
        return new ControlCoreSettings(ControlCoreApi.get().settings());
    }

    @Override
    public boolean airDanger() {
        return airDanger.get();
    }

    @Override
    public Subscription onAirDangerChange(Runnable listener) {
        return airDanger.onChange(change -> listener.run())::close;
    }
}
