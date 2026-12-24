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
import net.ofatech.multiversaltale.domain.model.place.Realism;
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

    private final Setting<String> realism;
    private final Setting<Integer> callReach;
    private final Setting<Integer> callWait;
    private final Setting<Boolean> travelInFights;
    private final Setting<Integer> survivorWait;
    private final Setting<Integer> roomSize;
    private final Setting<Integer> roomReach;
    private final Setting<Integer> roomSpeed;
    private final Setting<List<String>> leakyBlocks;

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
                                        "How long a day lasts on other places. Real: as in reality, a Moon day takes almost 24 hours. Balanced: shorter, a Moon day takes 4 hours. Off: as in the ordinary world."))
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
        Setting<Boolean> on = registry.register(SettingDefinition.server(MOD, key, SettingType.bool(), false)
                        .named(ours ? text(id, name) : Text.key(danger.title(), name))
                        .describedAs(
                                ours
                                        ? text(id + ".desc", description(danger))
                                        : Text.key(danger.texts().harm(), "Added by another mod."))
                        .inCategory(category))
                .value();
        Setting<Double> speed = registry.register(SettingDefinition.server(
                                MOD, key + "-speed", SettingType.decimal(0.1, 10), 1.0)
                        .named(
                                ours
                                        ? text(id + ".speed", name + ", speed")
                                        : Text.key(danger.title(), name + ", speed"))
                        .describedAs(text("settings.speed.desc", "How fast it acts. 1 is normal, 2 is twice as fast."))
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
    public Subscription onRealismChange(Runnable listener) {
        return realism.onChange(change -> listener.run())::close;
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
            case "cold" -> "Players freeze in the shade of places with almost no pressure.";
            case "heat" -> "Players burn in the direct sunlight of places with almost no pressure.";
            default -> "Players stop healing after a long time in radiation.";
        };
    }
}
