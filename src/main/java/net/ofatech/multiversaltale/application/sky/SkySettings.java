package net.ofatech.multiversaltale.application.sky;

import java.util.Optional;
import java.util.OptionalInt;
import net.ofatech.multiversaltale.domain.model.sky.Month;
import net.ofatech.multiversaltale.domain.model.sky.SkyRules;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;

/** What the sky's settings mean, for everything that needs a model. */
public final class SkySettings {

    private SkySettings() {}

    /** Empty when the settings leave the sky to Hytale. */
    public static Optional<SkyRules> rules(PlaceSettings settings) {
        int days = settings.yearDays();
        // shortcut: always Hytale's own moon pictures, ask the settings once ours exist.
        return SkyRules.of(
                settings.realism(),
                false,
                settings.moreEclipses() ? Month.NINE : Month.TWENTY_NINE,
                days == 0 ? OptionalInt.empty() : OptionalInt.of(days));
    }
}
