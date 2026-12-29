package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.Setting;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingType;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.PlaceRules;
import net.ofatech.multiversaltale.domain.model.place.Realism;
import net.ofatech.multiversaltale.domain.model.sky.PlanetWeather;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;

/** Our settings in ControlCore's registry, so they show in its panel and commands. */
public final class ControlCoreSettings implements PlaceSettings {

    private static final String MOD = "multiversaltale";

    private final Map<Danger, Setting<Boolean>> switches = new ConcurrentHashMap<>();
    private final Map<Danger, Setting<Double>> speeds = new ConcurrentHashMap<>();
    private final List<Runnable> dangerListeners = new CopyOnWriteArrayList<>();
    private final Map<Runnable, List<Subscription>> heard = new ConcurrentHashMap<>();
    private final SettingsApi registry;
    private final Text category;

    private final Map<String, Setting<Boolean>> kinds = new ConcurrentHashMap<>();
    private final Map<String, Setting<Boolean>> events = new ConcurrentHashMap<>();
    private final Setting<String> realism;
    private final Setting<Integer> jumpCap;
    private final Setting<Integer> driftDrag;
    private final Setting<Boolean> skyEvents;
    private final Setting<Boolean> skyNotices;
    private final Setting<Boolean> storms;
    private final Setting<Boolean> auroras;
    private final Setting<Boolean> meteors;
    private final Setting<Boolean> tornados;
    private final Setting<Boolean> dustStorms;
    private final Setting<Boolean> weatherHurts;
    private final Setting<Boolean> weatherBreaks;
    private final Setting<Boolean> seasons;
    private final Setting<Boolean> ownNotices;
    private final Setting<Boolean> ownStars;
    private final Setting<String> ownBodyStyle;
    private final Setting<Boolean> seasonCrops;
    private final Setting<Integer> yearDays;
    private final Setting<String> moonAndEclipses;
    private final Setting<Boolean> ownMoons;
    private volatile boolean moonsFailed;
    private final List<Runnable> rulesListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final Setting<Integer> callReach;
    private final Setting<Integer> callWait;
    private final Setting<Boolean> travelInFights;
    private final Setting<Boolean> safeReturn;
    private final Setting<String> stationHits;
    private final Setting<Integer> stationLimit;
    private final Setting<Integer> stationIron;
    private final Setting<Integer> stationCopper;
    private final Setting<Integer> microPlanetAir;
    private final Setting<Boolean> ghosts;
    private final Setting<Integer> ghostRange;
    private final Setting<Integer> ghostMinutes;
    private final Setting<Boolean> realmsDead;
    private final Setting<Boolean> exampleRealm;
    private final Setting<Boolean> otherUniverses;
    private final Setting<Integer> survivorWait;
    private final Setting<Integer> roomSize;
    private final Setting<Integer> roomReach;
    private final Setting<Integer> roomSpeed;
    private final Setting<List<String>> leakyBlocks;
    private final Setting<Boolean> coldWater;

    public ControlCoreSettings(SettingsApi settings) {
        registry = settings;
        settings.setModName(MOD, text("mod_name", "MultiversalTale"));
        category = text("settings.places", "Places");
        Danger.OURS.forEach(this::offer);
        realism = settings.register(SettingDefinition.server(
                                MOD, "realism", SettingType.choice("real", "balanced", "off"), "balanced")
                        .named(text("settings.realism", "Length of days"))
                        .describedAs(
                                text(
                                        "settings.realism.desc",
                                        "How long a day lasts on other places. Real: as in reality, a Moon day takes almost 24 hours. Balanced: shorter, a Moon day takes 4 hours. Off: as in the ordinary world. A change makes the Sun on the Moon jump once."))
                        .inCategory(category))
                .value();
        jumpCap = settings.register(SettingDefinition.server(
                                MOD, "jump-cap", SettingType.integer(3, PlaceRules.MOST_BLOCKS), PlaceRules.MOST_BLOCKS)
                        .named(text("settings.jump_cap", "Highest jump"))
                        .describedAs(
                                text(
                                        "settings.jump_cap.desc",
                                        "The most blocks anyone jumps on a place with a weak pull. A game choice, not science."))
                        .inCategory(category))
                .value();
        driftDrag = settings.register(SettingDefinition.server(MOD, "drift-drag", SettingType.integer(0, 50), 0)
                        .named(text("settings.drift_drag", "Drifting: drag"))
                        .describedAs(
                                text(
                                        "settings.drift_drag.desc",
                                        "Percent of their speed a drifting player loses each second. 0 is as in space. A game choice, not science."))
                        .inCategory(category))
                .value();
        skyEvents = settings.register(SettingDefinition.server(MOD, "sky-events", SettingType.bool(), true)
                        .named(text("settings.sky_events", "Sky events"))
                        .describedAs(text("settings.sky_events.desc", "Eclipses and other events show in the sky."))
                        .inCategory(category))
                .value();
        storms = weatherSwitch("storm", "Weather: storms", "Places whose sheet asks for storms have them.");
        auroras = weatherSwitch("aurora", "Weather: auroras", "Auroras show in the night sky.");
        meteors = weatherSwitch("meteors", "Weather: meteors", "Places whose sheet asks for meteors have them.");
        tornados = weatherSwitch("tornado", "Weather: tornados", "Places whose sheet asks for tornados have them.");
        dustStorms = weatherSwitch(
                "dust_storm",
                "Weather: dust storms",
                "Places whose sheet asks for dust storms have them. Poor sight only.");
        weatherHurts = settings.register(SettingDefinition.server(
                                MOD, "weather-hurts-players", SettingType.bool(), false)
                        .named(text("settings.weather_hurts", "Weather hurts players"))
                        .describedAs(text(
                                "settings.weather_hurts.desc",
                                "Lightning, meteors and tornados can hit players, and so can weather other mods add."))
                        .inCategory(category))
                .value();
        weatherBreaks = settings.register(
                        SettingDefinition.server(MOD, "weather-breaks-blocks", SettingType.bool(), false)
                                .named(text("settings.weather_breaks", "Weather breaks blocks"))
                                .describedAs(
                                        text(
                                                "settings.weather_breaks.desc",
                                                "Meteors leave small craters with a little ore. Unless the land is claimed, plain stone and soil in a build can break too, also stone from a furnace. Tornadoes strip leaves and wild plants, and cannot tell a hedge a player built from a wild one. Weather of other mods that says it breaks blocks can too, in ways we cannot check."))
                                .inCategory(category))
                .value();
        ownNotices = settings.register(SettingDefinition.player(MOD, "my-sky-notices", SettingType.bool(), true)
                        .named(text("settings.my_sky_notices", "Sky and season notices"))
                        .describedAs(text("settings.my_sky_notices.desc", "Tell me of sky events and new seasons."))
                        .inCategory(category))
                .value();
        ownStars = settings.register(SettingDefinition.player(MOD, "lower-stars", SettingType.bool(), true)
                        .named(text("settings.lower_stars", "Stars below in open space"))
                        .describedAs(text("settings.lower_stars.desc", "Show me stars below me too."))
                        .inCategory(category))
                .value();
        ownBodyStyle = settings.register(SettingDefinition.player(
                                MOD, "my-body-style", SettingType.choice("round", "blocky"), "round")
                        .named(text("settings.body_style", "Open-space body style"))
                        .describedAs(text(
                                "settings.body_style.desc", "How planets, moons and stars look to me in open space."))
                        .inCategory(category))
                .value();
        seasons = settings.register(SettingDefinition.server(MOD, "seasons", SettingType.bool(), true)
                        .named(text("settings.seasons", "Seasons"))
                        .describedAs(text("settings.seasons.desc", "The year has seasons."))
                        .inCategory(category))
                .value();
        seasonCrops = settings.register(SettingDefinition.server(MOD, "season-crops", SettingType.bool(), true)
                        .named(text("settings.season_crops", "Seasons: crops"))
                        .describedAs(text(
                                "settings.season_crops.desc",
                                "Crops under the open sky grow faster in spring and slower in winter."))
                        .inCategory(category))
                .value();
        skyNotices = settings.register(SettingDefinition.server(MOD, "sky-notices", SettingType.bool(), true)
                        .named(text("settings.sky_notices", "Sky events: notice"))
                        .describedAs(
                                text("settings.sky_notices.desc", "Players are told one game hour before an event."))
                        .inCategory(category))
                .value();
        yearDays = settings.register(SettingDefinition.server(MOD, "year-days", SettingType.integer(0, 364), 0)
                        .named(text("settings.year_days", "Length of the year"))
                        .describedAs(
                                text(
                                        "settings.year_days.desc",
                                        "Days in a year on Balanced. 0 is the real year of 365 days, else 8 to 364. A change makes the Sun on the Moon jump once."))
                        .inCategory(category))
                .value();
        moonAndEclipses = settings.register(
                        SettingDefinition.server(MOD, "moon-eclipses", SettingType.choice("real", "more"), "real")
                                .named(text("settings.moon_eclipses", "Moon and eclipses"))
                                .describedAs(
                                        text(
                                                "settings.moon_eclipses.desc",
                                                "Balanced only. real: eclipses come about as often as in reality. more: many more of them. A change makes the Sun on the Moon jump once."))
                                .inCategory(category))
                .value();
        ownMoons = settings.register(SettingDefinition.server(MOD, "own-moon-pictures", SettingType.bool(), false)
                        .named(text("settings.own_moons", "Our own moon pictures"))
                        .describedAs(
                                text(
                                        "settings.own_moons.desc",
                                        "Balanced and Real. Eight moons of our own instead of Hytale's five. On Balanced the month also changes from 5 days to 29, or 9 with More eclipses. New: look at it in the game first. A change makes the Sun on the Moon jump once."))
                        .inCategory(category))
                .value();
        callReach = settings.register(SettingDefinition.server(MOD, "call-reach", SettingType.integer(16, 10_000), 512)
                        .named(text("settings.call_reach", "Emergency call: reach"))
                        .describedAs(text(
                                "settings.call_reach.desc", "How many blocks away a call to everyone nearby is heard."))
                        .inCategory(category))
                .value();
        callWait = settings.register(SettingDefinition.server(MOD, "call-wait", SettingType.integer(5, 3600), 60)
                        .named(text("settings.call_wait", "Emergency call: wait"))
                        .describedAs(text("settings.call_wait.desc", "Seconds between two calls of the same player."))
                        .inCategory(category))
                .value();
        travelInFights = settings.register(SettingDefinition.server(MOD, "travel-in-fights", SettingType.bool(), false)
                        .named(text("settings.travel_in_fights", "Travel during a fight"))
                        .describedAs(text(
                                "settings.travel_in_fights.desc",
                                "Players may travel to places and back while they are in a fight."))
                        .inCategory(category))
                .value();
        survivorWait = settings.register(
                        SettingDefinition.server(MOD, "survivor-wait", SettingType.integer(1, 1440), 10)
                                .named(text("settings.survivor_wait", "Survivor's return: wait"))
                                .describedAs(
                                        text(
                                                "settings.survivor_wait.desc",
                                                "Minutes a player has to survive in space before they may go back without losing anything."))
                                .inCategory(category))
                .value();
        safeReturn = settings.register(SettingDefinition.server(MOD, "safe-return", SettingType.bool(), false)
                        .named(text("settings.safe_return", "Safe return instead of drifting"))
                        .describedAs(
                                text(
                                        "settings.safe_return.desc",
                                        "A player who gets 16 blocks away from where they last stood in space is put back there."))
                        .inCategory(category))
                .value();
        stationHits = settings.register(
                        SettingDefinition.server(MOD, "station-hits", SettingType.choice("close", "off"), "close")
                                .named(text("settings.station_hits", "Space station: hit by bodies"))
                                .describedAs(
                                        text(
                                                "settings.station_hits.desc",
                                                "For stations that stay still. close: it cannot be entered while a planet or moon covers it, and nothing is lost. off: nothing happens."))
                                .inCategory(category))
                .value();
        stationLimit = settings.register(SettingDefinition.server(MOD, "station-limit", SettingType.integer(1, 10), 1)
                        .named(text("settings.station_limit", "Space station: how many each"))
                        .describedAs(text("settings.station_limit.desc", "How many space stations a player may own."))
                        .inCategory(category))
                .value();
        stationIron = settings.register(SettingDefinition.server(MOD, "station-iron", SettingType.integer(0, 999), 40)
                        .named(text("settings.station_iron", "Space station: iron bars"))
                        .describedAs(text("settings.station_iron.desc", "Iron bars a space station costs."))
                        .inCategory(category))
                .value();
        stationCopper = settings.register(
                        SettingDefinition.server(MOD, "station-copper", SettingType.integer(0, 999), 20)
                                .named(text("settings.station_copper", "Space station: copper bars"))
                                .describedAs(text("settings.station_copper.desc", "Copper bars a space station costs."))
                                .inCategory(category))
                .value();
        microPlanetAir = settings.register(
                        SettingDefinition.server(MOD, "micro-planet-air", SettingType.integer(1, 1_000_000), 30_000)
                                .named(text("settings.micro_planet_air", "Space station: air for a micro-planet"))
                                .describedAs(
                                        text(
                                                "settings.micro_planet_air.desc",
                                                "With less than half this much air for 72 counted hours, a mi"
                                                        + "cro-planet becomes an ordinary station. Players cannot make a micro-planet yet."))
                                .inCategory(category))
                .value();
        ghosts = settings.register(SettingDefinition.server(MOD, "ghosts", SettingType.bool(), false)
                        .named(text("settings.ghosts", "Ghosts"))
                        .describedAs(
                                text(
                                        "settings.ghosts.desc",
                                        "A player who dies watches as a ghost. A ghost's typed commands are refused; other mods' screens and items may still work."))
                        .inCategory(category))
                .value();
        realmsDead = settings.register(SettingDefinition.server(MOD, "realms-dead", SettingType.bool(), false)
                        .named(text("settings.realms_dead", "Realms: the dead"))
                        .describedAs(
                                text(
                                        "settings.realms_dead.desc",
                                        "A realm whose sheet takes every death means nobody who dies becomes a ghost: "
                                                + "after the ordinary respawn they are moved to the realm. Off: no sheet's death counts."))
                        .inCategory(category))
                .value();
        exampleRealm = settings.register(SettingDefinition.server(MOD, "example-realm", SettingType.bool(), false)
                        .named(text("settings.example_realm", "Example realm"))
                        .describedAs(
                                text(
                                        "settings.example_realm.desc",
                                        "A calm pocket dimension players may enter with /realm enter and leave with /realm leave. Off: it does not show on the Places page or in /realm, and no world is made for it."))
                        .inCategory(category))
                .value();
        otherUniverses = settings.register(SettingDefinition.server(MOD, "other-universes", SettingType.bool(), false)
                        .named(text("settings.other_universes", "Other universes"))
                        .describedAs(
                                text(
                                        "settings.other_universes.desc",
                                        "Admins may visit a Mars of another universe, where it is always night. Off: it is not listed and no world is made for it; whoever is there can still go back."))
                        .inCategory(category))
                .value();
        ghostRange = settings.register(SettingDefinition.server(MOD, "ghost-range", SettingType.integer(8, 128), 32)
                        .named(text("settings.ghost_range", "Ghosts: distance"))
                        .describedAs(text("settings.ghost_range.desc", "Blocks a ghost may go from where it died."))
                        .inCategory(category))
                .value();
        ghostMinutes = settings.register(SettingDefinition.server(MOD, "ghost-minutes", SettingType.integer(0, 120), 10)
                        .named(text("settings.ghost_minutes", "Ghosts: minutes"))
                        .describedAs(
                                text("settings.ghost_minutes.desc", "How long a ghost lasts at most. 0 is no limit."))
                        .inCategory(category))
                .value();
        roomSize = settings.register(SettingDefinition.server(MOD, "room-size", SettingType.integer(64, 32_768), 4096)
                        .named(text("settings.room_size", "Rooms: size"))
                        .describedAs(
                                text("settings.room_size.desc", "How many blocks of air a basic Air Maker can fill."))
                        .inCategory(category))
                .value();
        roomReach = settings.register(SettingDefinition.server(MOD, "room-reach", SettingType.integer(8, 127), 64)
                        .named(text("settings.room_reach", "Rooms: distance"))
                        .describedAs(text(
                                "settings.room_reach.desc",
                                "How many blocks from its Air Maker a room can reach in each direction."))
                        .inCategory(category))
                .value();
        roomSpeed = settings.register(
                        SettingDefinition.server(MOD, "room-speed", SettingType.integer(100, 20_000), 2000)
                                .named(text("settings.room_speed", "Rooms: search speed"))
                                .describedAs(
                                        text(
                                                "settings.room_speed.desc",
                                                "How many blocks each world may search for holes in one tick. Lower is easier on the server and slower to notice a hole."))
                                .inCategory(category))
                .value();
        leakyBlocks = settings.register(
                        SettingDefinition.server(MOD, "leaky-blocks", SettingType.textList(200, 100), List.<String>of())
                                .named(text("settings.leaky_blocks", "Rooms: blocks that leak"))
                                .describedAs(
                                        text(
                                                "settings.leaky_blocks.desc",
                                                "Ids of blocks that let air through. Fences, bars, cages, ladders and leaves always do."))
                                .inCategory(category))
                .value();
        coldWater = settings.register(SettingDefinition.server(MOD, "cold-water", SettingType.bool(), false)
                        .named(text("settings.cold_water", "Cold water"))
                        .describedAs(
                                text(
                                        "settings.cold_water.desc",
                                        "On a place whose coldest temperature is known and below 0 C, water is the strongest cold. "
                                                + "Cold must be on too; suits and rooms protect as they do from other cold. Off by default."))
                        .inCategory(category))
                .value();
    }

    private Setting<Boolean> weatherSwitch(String kind, String name, String description) {
        String id = "settings.weather_" + kind;
        return registry.register(
                        SettingDefinition.server(MOD, "weather-" + kind.replace('_', '-'), SettingType.bool(), true)
                                .named(text(id, name))
                                .describedAs(text(id + ".desc", description))
                                .inCategory(category))
                .value();
    }

    static PlaceSettings connect() {
        return new ControlCoreSettings(ControlCoreApi.get().settings());
    }

    @Override
    public synchronized void offer(Danger danger) {
        if (switches.containsKey(danger)) {
            return;
        }
        boolean ours = Danger.OURS.contains(danger);
        String key = danger.settingKey();
        // Ours use the texts of our language files; an addon's own title names its danger.
        String id = ours ? "settings." + danger.path() : "";
        String name = "Danger: " + (ours ? name(danger) : danger.id());
        Setting<Boolean> on = registry.register(
                        SettingDefinition.server(MOD, key, SettingType.bool(), danger.equals(Danger.RADIATION))
                                .named(ours ? text(id, name) : Text.key(danger.title(), name))
                                .describedAs(
                                        ours
                                                ? text(id + ".desc", description(danger))
                                                : Text.key(danger.texts().harm(), "Added by another mod."))
                                .inCategory(category))
                .value();
        Setting<Double> speed = registry.register(
                        SettingDefinition.server(MOD, key + "-speed", SettingType.decimal(0.1, 10), 1.0)
                                .named(
                                        ours
                                                ? text(id + ".speed", name + ", speed")
                                                : Text.key(danger.title(), name + ", speed"))
                                .describedAs(
                                        danger.equals(Danger.RADIATION)
                                                ? text(
                                                        id + ".speed.desc",
                                                        "How fast other mods' radiation zones act. 1 is normal. It does not change a place's dose.")
                                                : text(
                                                        "settings.speed.desc",
                                                        "How fast it acts. 1 is normal, 2 is twice as fast."))
                                .inCategory(category))
                .value();
        switches.put(danger, on);
        speeds.put(danger, speed);
        dangerListeners.forEach(listener -> listen(listener, on, speed));
    }

    @Override
    public double speed(Danger danger) {
        offer(danger);
        return switches.get(danger).get() ? speeds.get(danger).get() : 0;
    }

    @Override
    public Realism realism() {
        return Realism.valueOf(realism.get().toUpperCase(Locale.ROOT));
    }

    @Override
    public int jumpCap() {
        return jumpCap.get();
    }

    @Override
    public int driftDrag() {
        return driftDrag.get();
    }

    @Override
    public Subscription onRealismChange(Runnable listener) {
        rulesListeners.add(listener);
        // All that changes a jump, or how long a month or a year is.
        List<Subscription> all = List.of(
                realism.onChange(change -> listener.run())::close,
                jumpCap.onChange(change -> listener.run())::close,
                yearDays.onChange(change -> listener.run())::close,
                moonAndEclipses.onChange(change -> listener.run())::close,
                ownMoons.onChange(change -> listener.run())::close);
        return () -> {
            rulesListeners.remove(listener);
            all.forEach(Subscription::close);
        };
    }

    @Override
    public boolean skyEvents() {
        return skyEvents.get();
    }

    @Override
    public boolean weatherKind(String kind) {
        return switch (kind) {
            case PlanetWeather.STORM -> storms.get();
            case PlanetWeather.AURORA -> auroras.get();
            case PlanetWeather.METEORS -> meteors.get();
            case PlanetWeather.TORNADO -> tornados.get();
            case PlanetWeather.DUST_STORM -> dustStorms.get();
            default -> {
                Setting<Boolean> added = kinds.get(kind);
                yield added == null || added.get();
            }
        };
    }

    @Override
    public synchronized void offerKind(String modId, net.ofatech.multiversaltale.domain.model.sky.WeatherKind kind) {
        if (kinds.containsKey(kind.id())) {
            return;
        }
        String name = kind.id().substring(kind.id().indexOf(':') + 1);
        kinds.put(
                kind.id(),
                registry.register(SettingDefinition.server(
                                        MOD, "weather-" + kind.id().replace(':', '.'), SettingType.bool(), true)
                                .named(text("settings.weather_added", "Weather: {name} (mod {mod})")
                                        .with("name", name, "mod", modId))
                                .describedAs(text(
                                                "settings.weather_added.desc",
                                                "Added by the mod {mod}. What it really does to players and blocks cannot be checked.")
                                        .with("mod", modId))
                                .inCategory(category))
                        .value());
    }

    @Override
    public synchronized void offerEvent(String modId, SkyEvent event) {
        if (events.containsKey(event.id())) {
            return;
        }
        String name = event.id().substring(event.id().indexOf(':') + 1);
        events.put(
                event.id(),
                registry.register(SettingDefinition.server(
                                        MOD, "event-" + event.id().replace(':', '.'), SettingType.bool(), true)
                                .named(text("settings.event_added", "Sky event: {name} (mod {mod})")
                                        .with("name", name, "mod", modId))
                                .describedAs(text(
                                                "settings.event_added.desc",
                                                "Added by the mod {mod}. Off: it does not come and the mod cannot start it.")
                                        .with("mod", modId))
                                .inCategory(category))
                        .value());
    }

    @Override
    public boolean skyEvent(String id) {
        Setting<Boolean> added = events.get(id);
        return added == null || added.get();
    }

    @Override
    public boolean weatherHurts() {
        return weatherHurts.get();
    }

    @Override
    public boolean weatherBreaksBlocks() {
        return weatherBreaks.get();
    }

    @Override
    public boolean skyNotices() {
        return skyNotices.get();
    }

    @Override
    public boolean skyNoticesFor(net.ofatech.multiversaltale.domain.model.PlayerId player) {
        return ownNotices.get(net.ofatech.controlcore.domain.model.PlayerId.of(player.value()));
    }

    @Override
    public boolean lowerStarsFor(net.ofatech.multiversaltale.domain.model.PlayerId player) {
        return ownStars.get(net.ofatech.controlcore.domain.model.PlayerId.of(player.value()));
    }

    @Override
    public boolean blockyBodiesFor(net.ofatech.multiversaltale.domain.model.PlayerId player) {
        return ownBodyStyle
                .get(net.ofatech.controlcore.domain.model.PlayerId.of(player.value()))
                .equals("blocky");
    }

    @Override
    public boolean seasons() {
        return seasons.get();
    }

    @Override
    public boolean seasonCrops() {
        return seasonCrops.get();
    }

    @Override
    public int yearDays() {
        int days = yearDays.get();
        return days == 0 ? 0 : Math.max(8, days);
    }

    @Override
    public boolean ownMoonPictures() {
        if (!ownMoons.get()) {
            moonsFailed = false;
            return false;
        }
        return !moonsFailed;
    }

    @Override
    public void moonPicturesFailed() {
        moonsFailed = true;
        // The month changes with it, as on a change of the settings.
        List.copyOf(rulesListeners).forEach(Runnable::run);
    }

    @Override
    public boolean moreEclipses() {
        return moonAndEclipses.get().equals("more");
    }

    @Override
    public int callReach() {
        return callReach.get();
    }

    @Override
    public int callWait() {
        return callWait.get();
    }

    @Override
    public int survivorWait() {
        return survivorWait.get();
    }

    @Override
    public boolean ghosts() {
        return ghosts.get();
    }

    @Override
    public int ghostRange() {
        return ghostRange.get();
    }

    @Override
    public int ghostMinutes() {
        return ghostMinutes.get();
    }

    @Override
    public boolean realmsDead() {
        return realmsDead.get();
    }

    @Override
    public boolean exampleRealm() {
        return exampleRealm.get();
    }

    @Override
    public Subscription onExampleRealmChange(Runnable listener) {
        return exampleRealm.onChange(change -> listener.run())::close;
    }

    @Override
    public boolean otherUniverses() {
        return otherUniverses.get();
    }

    @Override
    public Subscription onOtherUniversesChange(Runnable listener) {
        return otherUniverses.onChange(change -> listener.run())::close;
    }

    @Override
    public int roomSize() {
        return roomSize.get();
    }

    @Override
    public int roomReach() {
        return roomReach.get();
    }

    @Override
    public int roomSpeed() {
        return roomSpeed.get();
    }

    @Override
    public List<String> leakyBlocks() {
        return leakyBlocks.get();
    }

    @Override
    public boolean safeReturn() {
        return safeReturn.get();
    }

    @Override
    public boolean coldWater() {
        return coldWater.get();
    }

    @Override
    public boolean stationHits() {
        return stationHits.get().equals("close");
    }

    @Override
    public int stationLimit() {
        return stationLimit.get();
    }

    @Override
    public int stationIron() {
        return stationIron.get();
    }

    @Override
    public int stationCopper() {
        return stationCopper.get();
    }

    @Override
    public int microPlanetAir() {
        return microPlanetAir.get();
    }

    @Override
    public boolean travelInFights() {
        return travelInFights.get();
    }

    @Override
    public synchronized Subscription onDangerChange(Runnable listener) {
        dangerListeners.add(listener);
        switches.forEach((danger, on) -> listen(listener, on, speeds.get(danger)));
        return () -> {
            dangerListeners.remove(listener);
            List<Subscription> all = heard.remove(listener);
            if (all != null) {
                all.forEach(Subscription::close);
            }
        };
    }

    private void listen(Runnable listener, Setting<Boolean> on, Setting<Double> speed) {
        List<Subscription> all = heard.computeIfAbsent(listener, key -> new CopyOnWriteArrayList<>());
        all.add(on.onChange(change -> listener.run())::close);
        all.add(speed.onChange(change -> listener.run())::close);
    }

    /** The English text must match the English language file. */
    private static Text text(String key, String english) {
        return Text.key(MOD + "." + key, english);
    }

    private static String name(Danger danger) {
        return switch (danger.path()) {
            case "pressure" -> "no pressure";
            case "air" -> "no air";
            default -> danger.path();
        };
    }

    private static String description(Danger danger) {
        return switch (danger.path()) {
            case "pressure" -> "Players pass out and die in places with almost no pressure.";
            case "air" -> "Players choke in places without breathable air.";
            case "cold" ->
                "Players freeze in the shade of places with almost no pressure, and in open space far from a star, in its light too.";
            case "heat" ->
                "Players burn in the direct sunlight of places with almost no pressure, and in open space close to a star.";
            default ->
                "The radiation of places counts for ScienceCore's dose, and other mods' radiation zones stop healing.";
        };
    }
}
