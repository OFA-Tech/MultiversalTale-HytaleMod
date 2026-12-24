package net.ofatech.multiversaltale.application.place;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners.Owner;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners.Saved;

/** The places of this server, by the name of their world. */
public final class Places {

    private static final String OURS = "multiversaltale";

    private final PlaceSource source;
    private final WorldOwners owners;
    private final List<Claim> claims = new ArrayList<>();
    private boolean allModsStarted;
    private volatile Map<String, PlaceSheet> byWorld = Map.of();
    private volatile Map<String, SkyBody> bodies = Map.of();
    private volatile Map<String, String> mods = Map.of();
    private volatile List<PlaceCatalog.Problem> problems = List.of();

    /** For where there are no saved worlds. */
    public static Places withoutOwners(PlaceSource source) {
        return new Places(source, WorldOwners.NONE);
    }

    public Places(PlaceSource source, WorldOwners owners) {
        this.source = source;
        this.owners = owners;
        reload();
    }

    /** See {@link net.ofatech.multiversaltale.api.PlacesApi#register}. */
    public synchronized Subscription register(String modId, int priority, String sheet) {
        if (modId.isBlank() || modId.contains("\n")) {
            throw new IllegalArgumentException("modId needs a text");
        }
        String id = source.idOf(sheet);
        // Our ids and every world name that starts like ours.
        if (id.startsWith(OURS + ":") || id.startsWith(OURS + "_")) {
            throw new IllegalArgumentException(id + " is refused: ids starting with " + OURS + " are ours");
        }
        Claim claim = new Claim(modId, priority, id, sheet);
        claims.add(claim);
        reload();
        return () -> remove(claim);
    }

    private synchronized void remove(Claim claim) {
        if (claims.remove(claim)) {
            reload();
        }
    }

    /** From now on every mod has added its places. */
    public synchronized void allModsStarted() {
        allModsStarted = true;
        reload();
    }

    /** Reads all sheets again. Worlds that are already open keep their ground and sky. */
    public synchronized PlaceCatalog reload() {
        Map<String, List<Claim>> wanted = new TreeMap<>();
        claims.forEach(claim -> wanted.computeIfAbsent(worldName(claim.id), world -> new ArrayList<>())
                .add(claim));
        List<String> sheets = new ArrayList<>();
        Map<String, String> byMod = new HashMap<>();
        Set<String> off = new HashSet<>();
        Set<String> disputed = new HashSet<>();
        List<PlaceCatalog.Problem> refused = new ArrayList<>();
        wanted.forEach((world, competing) -> {
            Saved saved = owners.read(world);
            Optional<Claim> winner = winner(competing, saved);
            winner.ifPresentOrElse(
                    claim -> {
                        sheets.add(claim.sheet);
                        byMod.put(claim.id, claim.modId);
                    },
                    () -> disputed.add(world));
            for (Claim claim : competing) {
                boolean same = winner.filter(won -> won.modId.equals(claim.modId) && won.id.equals(claim.id))
                        .isPresent();
                if (same) {
                    continue;
                }
                off.add(claim.id);
                String reason = claim.id + " of " + claim.modId + " is off: "
                        + saved.owner()
                                .filter(owner -> saved.world())
                                .map(owner -> "the world " + world + " was made for " + owner.placeId() + " of "
                                        + owner.modId())
                                .orElseGet(() -> winner.map(won -> "the world name " + world + " is taken by " + won.id
                                                + " of " + won.modId)
                                        .orElse("the world " + world + " does not say whose it is"));
                refused.add(new PlaceCatalog.Problem(claim.id.replace(':', '.') + ".json", reason));
            }
        });
        owners.disputed(disputed);
        PlaceCatalog loaded = source.load(List.copyOf(sheets), Set.copyOf(off), allModsStarted);
        List<PlaceCatalog.Problem> all = new ArrayList<>(loaded.problems());
        all.addAll(refused);
        PlaceCatalog now = new PlaceCatalog(loaded.places(), loaded.sky(), List.copyOf(all));
        mods = byMod;
        byWorld = now.places().stream().collect(Collectors.toUnmodifiableMap(PlaceSheet::worldName, place -> place));
        bodies = now.sky().stream().collect(Collectors.toUnmodifiableMap(SkyBody::id, body -> body));
        problems = now.problems();
        return now;
    }

    /** The one the world was made for; while there is no world, the highest priority and then the alphabet. */
    private static Optional<Claim> winner(List<Claim> competing, Saved saved) {
        Comparator<Claim> order = Comparator.comparingInt((Claim claim) -> -claim.priority)
                .thenComparing(claim -> claim.modId)
                .thenComparing(claim -> claim.id);
        Optional<Claim> owner = saved.owner()
                .flatMap(known -> competing.stream()
                        .filter(claim -> claim.modId.equals(known.modId()) && claim.id.equals(known.placeId()))
                        .min(order));
        return owner.isPresent() || saved.world() ? owner : competing.stream().min(order);
    }

    private static String worldName(String id) {
        return id.replace(':', '_');
    }

    /**
     * Call before the world of this place is loaded or made.
     *
     * @throws IllegalStateException if the world belongs to another place
     */
    public synchronized void claimWorld(PlaceSheet place) {
        Owner mine = new Owner(mods.getOrDefault(place.id(), OURS), place.id());
        Saved saved = owners.read(place.worldName());
        boolean theirs = saved.owner().isPresent()
                ? saved.world() && !saved.owner().get().equals(mine)
                : saved.world() && !mine.modId().equals(OURS);
        if (theirs) {
            throw new IllegalStateException("the world " + place.worldName() + " was not made for " + place.id());
        }
        owners.claim(place.worldName(), mine);
    }

    public List<PlaceCatalog.Problem> problems() {
        return problems;
    }

    public Collection<PlaceSheet> all() {
        return byWorld.values();
    }

    public Optional<PlaceSheet> get(String id) {
        return byWorld.values().stream().filter(place -> place.id().equals(id)).findFirst();
    }

    /** The sun, planet or moon with this id. */
    public Optional<SkyBody> body(String id) {
        return Optional.ofNullable(bodies.get(id));
    }

    /** Empty in worlds that are not a place of ours. */
    public Optional<PlaceSheet> in(String world) {
        return Optional.ofNullable(byWorld.get(world));
    }

    /** Not a record: the same sheet added twice must be two. */
    private static final class Claim {

        private final String modId;
        private final int priority;
        private final String id;
        private final String sheet;

        private Claim(String modId, int priority, String id, String sheet) {
            this.modId = modId;
            this.priority = priority;
            this.id = id;
            this.sheet = sheet;
        }
    }
}
