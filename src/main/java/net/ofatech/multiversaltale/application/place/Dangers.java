package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.api.DangersApi;
import net.ofatech.multiversaltale.application.sky.SkyList;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.DangerSources;
import net.ofatech.multiversaltale.domain.ports.place.EntryTable;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The dangers of this server: ours and those of other mods. */
@AutoService(DangersApi.class)
public final class Dangers implements DangersApi {

    private final Log log;
    private final SkyList<Danger> added;
    private final Map<String, String> settingKeys = new HashMap<>();
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private Consumer<Danger> offer = danger -> {};
    private volatile DangerSources sources = (danger, player, spot) -> List.of();

    public Dangers(Log log) {
        this.log = log;
        added = new SkyList<>(Danger::id, log);
        Danger.OURS.forEach(danger -> settingKeys.put(danger.settingKey(), danger.id()));
    }

    @Override
    public synchronized Subscription register(String modId, int priority, Danger danger) {
        String key = danger.settingKey();
        String other = settingKeys.getOrDefault(key, danger.id());
        if (!other.equals(danger.id())) {
            throw new IllegalArgumentException(
                    danger.id() + " is refused: its setting " + key + " already belongs to " + other);
        }
        Subscription entry = added.add(modId, priority, danger);
        settingKeys.put(key, danger.id());
        offer.accept(danger);
        return entry;
    }

    /** Ours first, so that each of ours keeps its opposite. */
    List<Danger> all() {
        Map<String, Danger> all = new LinkedHashMap<>();
        Danger.OURS.forEach(danger -> all.put(danger.id(), danger));
        added.all().forEach(danger -> all.put(danger.id(), danger));
        return List.copyOf(all.values());
    }

    /** @param settings gives each danger its switch and speed */
    synchronized void start(EntryTable<Danger> shared, Consumer<Danger> settings) {
        offer = settings;
        added.start(shared);
        all().forEach(offer);
    }

    void sources(DangerSources found) {
        sources = found;
    }

    synchronized void stop() {
        added.stop();
        offer = danger -> {};
        sources = (danger, player, spot) -> List.of();
    }

    /** What other mods add to a danger at this spot, from 0 to 1. */
    double added(Danger danger, PlayerId player, Spot spot) {
        double sum = 0;
        for (double strength : sources.strengths(danger.id(), player, spot)) {
            if (strength >= 0) {
                sum += strength;
            } else if (reported.add(danger.id())) {
                log.warn("A mod answered " + strength + " for the strength of " + danger.id() + ". It counts as 0");
            }
        }
        return Math.min(sum, 1);
    }
}
