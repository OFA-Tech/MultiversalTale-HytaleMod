package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.ofatech.multiversaltale.api.DangersApi;
import net.ofatech.multiversaltale.application.component.Failures;
import net.ofatech.multiversaltale.application.sky.SkyList;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.ModIds;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The dangers of this server: ours and those of other mods. */
@AutoService(DangersApi.class)
public final class Dangers implements DangersApi {

    /** What ControlCore accepts as the key of a setting. */
    private static final Pattern SETTING = Pattern.compile("[a-z0-9][a-z0-9_.-]{0,127}");

    private final Log log;
    private final SkyList<Danger> added;
    private final Map<String, String> settingKeys = new ConcurrentHashMap<>();
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private final Failures failures = new Failures();
    /** Ids of dangers that are left out because their settings could not be made. */
    private final Set<String> broken = ConcurrentHashMap.newKeySet();

    private Consumer<Danger> offer = danger -> {};
    private volatile DangerSources sources = (danger, player, spot) -> List.of();

    public Dangers(Log log) {
        this.log = log;
        added = new SkyList<>(Danger::id, log);
        Danger.OURS.forEach(danger -> settingKeys.put(danger.settingKey(), danger.id()));
    }

    @Override
    public Subscription register(String modId, int priority, Danger danger) {
        ModIds.refuseOurs(modId);
        return add(modId, priority, danger);
    }

    void registerOurs() {
        Danger.OURS.forEach(danger -> add(ModIds.OURS, 0, danger));
    }

    private synchronized Subscription add(String modId, int priority, Danger danger) {
        String refusal = refusal(danger, settingKeys);
        if (refusal != null) {
            throw new IllegalArgumentException(danger.id() + " is refused: " + refusal);
        }
        String key = danger.settingKey();
        Subscription entry = added.add(modId, priority, danger);
        String before = settingKeys.put(key, danger.id());
        try {
            offer.accept(danger);
        } catch (Throwable e) {
            entry.close();
            if (before == null) {
                settingKeys.remove(key);
            }
            throw e;
        }
        broken.remove(danger.id());
        return entry;
    }

    /** Why this danger cannot be added, or null. */
    private static String refusal(Danger danger, Map<String, String> keys) {
        if (danger.id().startsWith(Danger.OURS_PREFIX) && Danger.OURS.stream().noneMatch(our -> our == danger)) {
            return "ids that start with " + Danger.OURS_PREFIX + " are ours";
        }
        String key = danger.settingKey();
        if (!SETTING.matcher(key + "-speed").matches()) {
            return "its setting " + key + "-speed must start with a letter or a digit and have at most 128 characters";
        }
        String other = keys.getOrDefault(key, danger.id());
        return other.equals(danger.id()) ? null : "its setting " + key + " already belongs to " + other;
    }

    /**
     * Ours first, so that each of ours keeps its opposite. Mods can also write into the shared table without
     * {@link #register}, so what it gives is checked again.
     */
    List<Danger> all() {
        Map<String, Danger> all = new LinkedHashMap<>();
        Danger.OURS.forEach(danger -> all.put(danger.id(), danger));
        Map<String, String> keys = new HashMap<>(settingKeys);
        added.all().stream().sorted(Comparator.comparing(Danger::id)).forEach(danger -> {
            String refusal = refusal(danger, keys);
            if (refusal == null) {
                keys.put(danger.settingKey(), danger.id());
                all.put(danger.id(), danger);
            } else if (Danger.OURS.stream().noneMatch(our -> our == danger) && reported.add("entry " + danger.id())) {
                log.warn("The danger " + danger.id() + " is left out: " + refusal);
            }
        });
        all.keySet().removeAll(broken);
        return List.copyOf(all.values());
    }

    /** The speed an admin chose. A danger whose setting cannot be read is off, and costs no other. */
    double speed(PlaceSettings settings, Danger danger) {
        try {
            double speed = settings.speed(danger);
            failures.worked("setting " + danger.id());
            return speed;
        } catch (Throwable e) {
            failures.report(
                    log,
                    "setting " + danger.id(),
                    "The setting of the danger " + danger.id() + " cannot be read, so it is off",
                    e);
            return 0;
        }
    }

    /** @param settings gives each danger its switch and speed */
    synchronized void start(EntryTable<Danger> shared, Consumer<Danger> settings) {
        offer = settings;
        added.start(shared);
        for (Danger danger : all()) {
            try {
                offer.accept(danger);
            } catch (Throwable e) {
                broken.add(danger.id());
                log.error("The danger " + danger.id() + " is left out: its setting cannot be made", e);
            }
        }
    }

    void sources(DangerSources found) {
        sources = found;
    }

    synchronized void stop() {
        added.stop();
        offer = danger -> {};
        sources = (danger, player, spot) -> List.of();
    }

    void forget(PlayerId player) {
        failures.forget(player);
    }

    /** What other mods add to a danger at this spot, from 0 to 1. */
    double added(Danger danger, PlayerId player, Spot spot) {
        double sum = 0;
        String what = "strength " + danger.id() + " " + player.value();
        String bad = null;
        List<Double> strengths;
        try {
            strengths = sources.strengths(danger.id(), player, spot);
        } catch (Throwable e) {
            failures.report(
                    log, what, "The other mods could not be asked about " + danger.id() + ". It counts as 0", e);
            return 0;
        }
        for (double strength : strengths) {
            if (strength >= 0 && Double.isFinite(strength)) {
                sum += strength;
            } else {
                bad = String.valueOf(strength < 0 ? "below 0" : strength);
            }
        }
        if (bad == null) {
            failures.worked(what);
        } else if (failures.news(what, bad)) {
            log.warn("A mod answered " + bad + " for the strength of " + danger.id() + ". It counts as 0");
        }
        return Math.min(sum, 1);
    }
}
