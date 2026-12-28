package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Hits;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * {@code stations.json}. Unlike {@link JsonFile}, a file that cannot be read is not moved aside: starting empty would
 * hand out spots that are already built on.
 */
public final class JsonStationStore implements StationStore {

    private static final int VERSION = 1;

    private final Path file;
    private final Log log;
    private final Map<String, Station> stations = new LinkedHashMap<>();
    /** Records we cannot read, written back as they were. */
    private final List<JsonElement> damaged = new ArrayList<>();

    private final Map<String, String> names = new LinkedHashMap<>();
    /** Names we cannot read, by player. Only an owner's is written back: their station stays unused because of it. */
    private final Map<String, JsonElement> badNames = new LinkedHashMap<>();
    /** Ids of the records in {@link #damaged}, whose hit notes are kept too. */
    private final Set<String> damagedIds = new HashSet<>();

    private final Set<String> damagedOwners = new HashSet<>();
    private final Map<String, HitNotes> hits = new LinkedHashMap<>();
    private int nextSpot;
    private final boolean readable;

    public JsonStationStore(Path folder, Log log) {
        file = folder.resolve("stations.json");
        this.log = log;
        readable = load();
    }

    private boolean load() {
        if (!Files.exists(file)) {
            return true;
        }
        try {
            JsonObject saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (saved.get("version").getAsInt() > VERSION) {
                throw new IllegalStateException("made by a newer version of the mod");
            }
            nextSpot = saved.get("nextSpot").getAsInt();
            if (saved.has("names")) {
                saved.getAsJsonObject("names").entrySet().forEach(entry -> {
                    if (entry.getValue().isJsonPrimitive()) {
                        names.put(entry.getKey(), entry.getValue().getAsString());
                    } else {
                        badNames.put(entry.getKey(), entry.getValue());
                    }
                });
            }
            List<String> badHits = new ArrayList<>();
            if (saved.has("hits")) {
                saved.getAsJsonObject("hits").entrySet().forEach(entry -> {
                    try {
                        hits.put(entry.getKey(), notes(entry.getValue().getAsJsonObject()));
                    } catch (RuntimeException e) {
                        badHits.add(entry.getKey());
                    }
                });
            }
            for (JsonElement record : saved.getAsJsonArray("stations")) {
                try {
                    Station station = read(record.getAsJsonObject());
                    nextSpot = Math.max(nextSpot, station.spot() + 1);
                    String owner = station.owner().value().toString();
                    if (badNames.containsKey(owner)) {
                        damagedOwners.add(owner);
                        setAside(record, new IllegalStateException("its owner's name cannot be read"));
                    } else {
                        stations.put(station.id(), station);
                    }
                } catch (RuntimeException e) {
                    setAside(record, e);
                }
            }
            List<String> dropped = badNames.keySet().stream()
                    .filter(player -> !damagedOwners.contains(player))
                    .toList();
            return dropped.isEmpty() && badHits.isEmpty() || keepOriginal(dropped, badHits);
        } catch (IOException | RuntimeException e) {
            log.error("The stations in " + file + " cannot be read, so none can be made or changed", e);
            return false;
        }
    }

    private void setAside(JsonElement record, RuntimeException why) {
        damaged.add(record);
        String id = text(record, "id");
        damagedIds.add(id);
        log.error(
                "The station " + text(record, "name") + " (" + id + ") in " + file
                        + " cannot be read; it is kept there and not used",
                why);
    }

    private static String text(JsonElement record, String key) {
        return record.isJsonObject() && record.getAsJsonObject().get(key) instanceof JsonPrimitive value
                ? value.getAsString()
                : "?";
    }

    /** False when no copy could be made; then nothing may be written over the file. */
    private boolean keepOriginal(List<String> dropped, List<String> badHits) {
        List<String> what = new ArrayList<>();
        dropped.forEach(player -> what.add("the name of player " + player + ", of the stations " + stationsOf(player)));
        badHits.forEach(id -> what.add("the hit notes of the station "
                + Optional.ofNullable(stations.get(id)).map(Station::name).orElse("?") + " (" + id + ")"));
        try {
            Path copy = JsonFile.keepCopy(file, ".skipped");
            what.forEach(
                    one -> log.warn("Cannot read " + one + " in " + file + "; the file as it was is kept as " + copy));
            return true;
        } catch (IOException e) {
            log.error(
                    "Cannot read " + String.join("; ", what) + " in " + file + ", and no copy of it could be made, "
                            + "so no station can be made or changed",
                    e);
            return false;
        }
    }

    private List<String> stationsOf(String player) {
        List<String> found = new ArrayList<>();
        stations.values().stream()
                .filter(station -> station.owner().value().toString().equals(player)
                        || station.members().stream()
                                .anyMatch(member -> member.value().toString().equals(player)))
                .forEach(station -> found.add(station.name() + " (" + station.id() + ")"));
        damaged.stream()
                .filter(record -> text(record, "owner").equals(player))
                .forEach(record -> found.add(text(record, "name") + " (" + text(record, "id") + ")"));
        return found;
    }

    private static Station read(JsonObject saved) {
        Set<PlayerId> members = new HashSet<>();
        saved.getAsJsonArray("members").forEach(member -> members.add(player(member)));
        return new Station(
                saved.get("id").getAsString(),
                saved.get("spot").getAsInt(),
                saved.get("name").getAsString(),
                player(saved.get("owner")),
                members,
                Station.State.valueOf(saved.get("state").getAsString()),
                saved.get("claim").getAsString(),
                // Stations from before the link are all by the Moon.
                saved.has("link") ? saved.get("link").getAsString() : OpenSpace.HOME,
                still(saved),
                // Stations from before micro-planets are not one.
                saved.has("microPlanet") && saved.get("microPlanet").getAsBoolean(),
                // Stations from before lanes have no lane.
                saved.has("lane") ? Optional.of(saved.get("lane").getAsString()) : Optional.empty(),
                saved.has("laneKm") ? OptionalDouble.of(saved.get("laneKm").getAsDouble()) : OptionalDouble.empty(),
                // Stations from before shrinking have no shrink time.
                saved.has("shrinkSeconds") ? saved.get("shrinkSeconds").getAsLong() : 0L);
    }

    private static Optional<Vec> still(JsonObject saved) {
        return saved.has("still") ? Optional.of(vec(saved.getAsJsonArray("still"))) : Optional.empty();
    }

    private static Vec vec(JsonArray spot) {
        return new Vec(
                spot.get(0).getAsDouble(),
                spot.get(1).getAsDouble(),
                spot.get(2).getAsDouble());
    }

    private static JsonArray array(Vec spot) {
        JsonArray array = new JsonArray();
        array.add(spot.x());
        array.add(spot.y());
        array.add(spot.z());
        return array;
    }

    private static HitNotes notes(JsonObject saved) {
        List<Hits.Hit> announced = new ArrayList<>();
        saved.getAsJsonArray("announced").forEach(element -> {
            JsonObject hit = element.getAsJsonObject();
            announced.add(new Hits.Hit(
                    hit.get("body").getAsString(),
                    hit.get("from").getAsDouble(),
                    hit.get("to").getAsDouble()));
        });
        return new HitNotes(
                vec(saved.getAsJsonArray("spot")),
                announced,
                saved.get("passed").getAsString());
    }

    private static PlayerId player(JsonElement id) {
        return PlayerId.of(UUID.fromString(id.getAsString()));
    }

    @Override
    public boolean readable() {
        return readable;
    }

    @Override
    public synchronized List<Station> all() {
        return List.copyOf(stations.values());
    }

    @Override
    public synchronized OptionalInt takeSpot(IntPredicate fits) {
        int before = nextSpot;
        int spot = skipSpot(fits);
        if (spot == FULL) {
            return OptionalInt.of(FULL);
        }
        if (write()) {
            return OptionalInt.of(spot);
        }
        nextSpot = before;
        return OptionalInt.empty();
    }

    @Override
    public synchronized int skipSpot(IntPredicate fits) {
        int spot = nextSpot;
        while (spot < StationGrid.END && !fits.test(spot)) {
            spot++;
        }
        if (spot >= StationGrid.END) {
            return FULL;
        }
        nextSpot = spot + 1;
        return spot;
    }

    @Override
    public synchronized boolean save(Station station) {
        return saveAll(List.of(station));
    }

    @Override
    public synchronized boolean saveAll(List<Station> changed) {
        var before = new LinkedHashMap<>(stations);
        changed.forEach(station -> stations.put(station.id(), station));
        if (write()) {
            return true;
        }
        stations.clear();
        stations.putAll(before);
        return false;
    }

    @Override
    public synchronized boolean remove(String id) {
        Station before = stations.remove(id);
        if (write()) {
            return true;
        }
        if (before != null) {
            stations.put(id, before);
        }
        return false;
    }

    @Override
    public synchronized void remember(PlayerId player, String name) {
        if (!name.equals(names.put(player.value().toString(), name))) {
            write();
        }
    }

    @Override
    public synchronized Optional<String> name(PlayerId player) {
        return Optional.ofNullable(names.get(player.value().toString()));
    }

    @Override
    public synchronized Optional<HitNotes> hitNotes(String station) {
        return Optional.ofNullable(hits.get(station));
    }

    @Override
    public synchronized void note(String station, HitNotes notes) {
        if (!notes.equals(hits.put(station, notes))) {
            write();
        }
    }

    private boolean write() {
        if (!readable) {
            return false;
        }
        JsonArray records = new JsonArray();
        damaged.forEach(records::add);
        for (Station station : stations.values()) {
            JsonObject record = new JsonObject();
            record.addProperty("id", station.id());
            record.addProperty("spot", station.spot());
            record.addProperty("name", station.name());
            record.addProperty("owner", station.owner().value().toString());
            JsonArray members = new JsonArray();
            station.members().forEach(member -> members.add(member.value().toString()));
            record.add("members", members);
            record.addProperty("state", station.state().name());
            record.addProperty("claim", station.claim());
            record.addProperty("link", station.link());
            record.addProperty("microPlanet", station.microPlanet());
            station.lane().ifPresent(lane -> record.addProperty("lane", lane));
            station.laneKm().ifPresent(km -> record.addProperty("laneKm", km));
            record.addProperty("shrinkSeconds", station.shrinkSeconds());
            station.still().ifPresent(spot -> record.add("still", array(spot)));
            records.add(record);
        }
        JsonObject saved = new JsonObject();
        saved.addProperty("version", VERSION);
        saved.addProperty("nextSpot", nextSpot);
        saved.add("stations", records);
        JsonObject known = new JsonObject();
        names.forEach(known::addProperty);
        badNames.forEach((player, name) -> {
            if (damagedOwners.contains(player) && !names.containsKey(player)) {
                known.add(player, name);
            }
        });
        saved.add("names", known);
        JsonObject noted = new JsonObject();
        hits.forEach((id, notes) -> {
            if (!stations.containsKey(id) && !damagedIds.contains(id)) {
                return;
            }
            JsonArray announced = new JsonArray();
            notes.announced().forEach(hit -> {
                JsonObject one = new JsonObject();
                one.addProperty("body", hit.body());
                one.addProperty("from", hit.from());
                one.addProperty("to", hit.to());
                announced.add(one);
            });
            JsonObject entry = new JsonObject();
            entry.add("spot", array(notes.spot()));
            entry.add("announced", announced);
            entry.addProperty("passed", notes.passed());
            noted.add(id, entry);
        });
        saved.add("hits", noted);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path next = file.resolveSibling("stations.json.tmp");
            Files.writeString(
                    next,
                    new GsonBuilder()
                            .serializeNulls()
                            .setPrettyPrinting()
                            .create()
                            .toJson(saved));
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            log.error("Could not save the stations to " + file, e);
            return false;
        }
    }
}
