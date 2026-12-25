package net.ofatech.multiversaltale.application.sky;

import com.google.auto.service.AutoService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.Season;
import net.ofatech.multiversaltale.domain.model.sky.SeasonSet;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.model.sky.SkyMoment;
import net.ofatech.multiversaltale.domain.ports.place.SkyTables;

/** Brings our own sky events and seasons, and joins them with those of other mods and admins. */
@AutoService(FeatureModule.class)
public final class SkyModule implements FeatureModule {

    private static final String MOD = "multiversaltale";

    private static final List<SkyEvent> EVENTS = List.of(
            eclipse("solar_eclipse", SkyMoment.SOLAR_ECLIPSE, SkyEvent.MAIN_WORLD, "MT_Solar_Eclipse"),
            eclipse("lunar_eclipse", SkyMoment.LUNAR_ECLIPSE, SkyEvent.MAIN_WORLD, "MT_Lunar_Eclipse"),
            // While the Earth's shadow is on the Moon, the Earth covers the Sun there.
            eclipse("moon_eclipse", SkyMoment.LUNAR_ECLIPSE, "multiversaltale:moon", "MT_Moon_Eclipse"),
            // The main world has no sheet, so its one kind of weather is an entry like any other.
            SkyEvent.builder(MOD + ":aurora", MOD + ".sky.aurora", SkyMoment.NIGHT)
                    .chance(0.05)
                    .weather("MT_Aurora")
                    .rank(5)
                    .kind(PlanetWeather.AURORA)
                    .build());

    /** The crop numbers average 1, so a whole year grows as much as without seasons. */
    private static final SeasonSet SEASONS = new SeasonSet(
            MOD + ":four_seasons",
            List.of(season("spring", 1.5), season("summer", 1), season("autumn", 1), season("winter", 0.5)));

    private final SkyEntries entries;
    private Subscription booted = () -> {};

    public SkyModule(SkyEntries entries) {
        this.entries = entries;
    }

    @Override
    public void setup(ModuleContext context) {
        EVENTS.forEach(event -> entries.events().add(MOD, 0, event));
        entries.seasons().add(MOD, 0, SEASONS);
        booted = context.events().subscribe(ServerStarted.class, event -> entries.allModsStarted());
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(SkyTables.class).ifPresent(entries::start);
    }

    @Override
    public void shutdown() {
        booted.close();
        entries.stop();
    }

    private static SkyEvent eclipse(String name, SkyMoment when, String place, String weather) {
        return new SkyEvent(
                MOD + ":" + name, MOD + ".sky." + name, when, 1, Set.of(place), 0, Optional.of(weather), 100, true);
    }

    private static Season season(String id, double crops) {
        return new Season(id, MOD + ".season." + id, 1, crops);
    }
}
