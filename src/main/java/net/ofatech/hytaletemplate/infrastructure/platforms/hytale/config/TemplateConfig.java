package net.ofatech.hytaletemplate.infrastructure.platforms.hytale.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import net.ofatech.hytaletemplate.domain.model.ModSettings;

/** Shape of {@code Settings.json} in the mod's data folder. Keys must start with a capital letter. */
final class TemplateConfig {

    static final BuilderCodec<TemplateConfig> CODEC = BuilderCodec.builder(TemplateConfig.class, TemplateConfig::new)
            .append(
                    new KeyedCodec<>("WelcomeEnabled", Codec.BOOLEAN),
                    (config, value) -> config.welcomeEnabled = value == null || value,
                    config -> config.welcomeEnabled)
            .add()
            .append(
                    new KeyedCodec<>("WelcomeMessage", Codec.STRING),
                    (config, value) -> config.welcomeMessage = value,
                    config -> config.welcomeMessage)
            .add()
            .append(
                    new KeyedCodec<>("GreetingFormat", Codec.STRING),
                    (config, value) -> config.greetingFormat = value,
                    config -> config.greetingFormat)
            .add()
            .build();

    private boolean welcomeEnabled = ModSettings.DEFAULTS.welcomeEnabled();
    private String welcomeMessage = ModSettings.DEFAULTS.welcomeMessage();
    private String greetingFormat = ModSettings.DEFAULTS.greetingFormat();

    ModSettings toSettings() {
        return new ModSettings(
                welcomeEnabled,
                welcomeMessage != null ? welcomeMessage : ModSettings.DEFAULTS.welcomeMessage(),
                greetingFormat != null ? greetingFormat : ModSettings.DEFAULTS.greetingFormat());
    }
}
