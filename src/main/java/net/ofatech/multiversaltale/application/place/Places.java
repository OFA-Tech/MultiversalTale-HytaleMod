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
import java.util.function.Function;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.sky.SkyBody;
import net.ofatech.multiversaltale.domain.ports.game.HelixCoreOffers;
import net.ofatech.multiversaltale.domain.ports.place.PlaceSource;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners.Owner;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners.Saved;

/** The places of this server, by the name of their world. */
public final class Places {

    private volatile int reloads;
    private static final String OURS = "multiversaltale";
    /** The example realm, open only while the admin's "Example realm" setting is on. */
    private static final String QUIET_HOLLOW = "multiversaltale:quiet_hollow";

    private volatile boolean exampleRealm = false;

    /** Other universes and everything in them: for admins, while the setting is on. */
    private volatile Map<String, String> universeOf = Map.of();

    private volatile Map<String, String> sourceOf = Map.of();

    private volatile boolean otherUniverses = false;

    private final PlaceSource source;
    private final WorldOwners owners;
    private final List<Claim> claims = new ArrayList<>();
    private boolean allModsStarted;
    private volatile Map<String, PlaceSheet> byWorld = Map.of();
    private volatile Map<String, SkyBody> bodies = Map.of();
    private volatile Optional<PlaceSheet> main = Optional.empty();
    private volatile Map<String, String> mods = Map.of();
    private volatile Map<String, Realm> realms = Map.of();
    private volatile List<PlaceCatalog.Problem> problems = List.of();
    private volatile List<PlaceSheet> deathRealms = List.of();
    /** Set once the HelixCore link is up; null when there is no HelixCore or it is too old. */
    private volatile HelixCoreOffers helixCore;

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
        if (modId.isBlank() || modId.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("modId needs a text");
        }
        String id = source.idOf(sheet);
        // Our ids and every world name that starts like ours.
        if (id.startsWith(OURS + ":") || id.startsWith(OURS + "_")) {
            throw new IllegalArgumentException(id + " is refused: ids starting with " + OURS + " are ours");
        }
        Claim claim = new Claim(modId, priority, id, sheet);
        claims.add(claim);
        try {
            reload();
        } catch (RuntimeException e) {
            claims.remove(claim);
            throw e;
        }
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

    private Function<PlaceSheet, List<String>> missingFiles = place -> List.of();

    /** Asked for every place once every mod has added its places, because the game has read its files by then. */
    synchronized void checkFilesWith(Function<PlaceSheet, List<String>> check) {
        missingFiles = check;
    }

    /** Goes up each time the sheets are read, so that what was remembered about a place can be forgotten. */
    int reloads() {
        return reloads;
    }

    /** Turns the example realm on or off; takes effect at once, without a restart. */
    public void setExampleRealm(boolean on) {
        exampleRealm = on;
    }

    public void setOtherUniverses(boolean on) {
        otherUniverses = on;
    }

    boolean otherUniverse(String id) {
        return universeOf.containsKey(id);
    }

    Optional<String> universeOf(String id) {
        return Optional.ofNullable(universeOf.get(id)).filter(universe -> shown(id));
    }

    Optional<String> counterpart(String id, String universeId) {
        return sourceOf.entrySet().stream()
                .filter(entry -> entry.getValue().equals(id))
                .map(Map.Entry::getKey)
                .filter(found -> universeOf(found).filter(universeId::equals).isPresent())
                .sorted()
                .findFirst();
    }

    Optional<String> sourceOf(String id) {
        return Optional.ofNullable(sourceOf.get(id))
                .filter(source -> get(id).isPresent() && get(source).isPresent());
    }

    private boolean shown(PlaceSheet place) {
        return shown(place.id());
    }

    private boolean shown(String id) {
        return (exampleRealm || !QUIET_HOLLOW.equals(id)) && (otherUniverses || !otherUniverse(id));
    }

    /** Reads all sheets again. Worlds that are already open keep their ground and sky. */
    public synchronized PlaceCatalog reload() {
        reloads++;
        Map<String, List<Claim>> wanted = new TreeMap<>();
        claims.forEach(claim -> wanted.computeIfAbsent(worldName(claim.id), world -> new ArrayList<>())
                .add(claim));
        List<String> sheets = new ArrayList<>();
        Map<String, String> byMod = new HashMap<>();
        Map<String, Integer> priorities = new HashMap<>();
        Set<String> off = new HashSet<>();
        Set<String> disputed = new HashSet<>();
        List<PlaceCatalog.Problem> refused = new ArrayList<>();
        wanted.forEach((world, competing) -> {
            Saved saved;
            Optional<Claim> winner;
            String unreadable = null;
            try {
                saved = owners.read(world);
                winner = winner(competing, saved);
            } catch (RuntimeException e) {
                // A place that is on stays with its mod: a file that is locked for a moment must not send players away.
                saved = new Saved(Optional.empty(), true);
                winner = on(competing, world);
                unreadable = "the world " + world + " cannot be read at the moment: " + e.getMessage();
            }
            winner.ifPresentOrElse(
                    claim -> {
                        sheets.add(claim.sheet);
                        byMod.put(claim.id, claim.modId);
                        priorities.put(claim.id, claim.priority);
                    },
                    () -> disputed.add(world));
            for (Claim claim : competing) {
                boolean same = winner.filter(won -> won.modId.equals(claim.modId) && won.id.equals(claim.id))
                        .isPresent();
                if (same) {
                    continue;
                }
                off.add(claim.id);
                String why = unreadable != null ? unreadable : whyOff(world, saved, winner);
                String reason = claim.id + " of " + claim.modId + " is off: " + why;
                refused.add(
                        new PlaceCatalog.Problem(claim.id.replace(':', '.') + ".json", reason, Optional.of(claim.id)));
            }
        });
        PlaceCatalog loaded = source.load(List.copyOf(sheets), Set.copyOf(off), allModsStarted);
        owners.disputed(disputed);
        List<PlaceCatalog.Problem> all = new ArrayList<>(loaded.problems());
        all.addAll(refused);
        if (allModsStarted) {
            for (PlaceSheet place : loaded.places()) {
                String file = place.id().replace(':', '.') + ".json";
                missingFiles.apply(place).forEach(reason -> all.add(new PlaceCatalog.Problem(file, reason)));
            }
        }
        PlaceCatalog now = new PlaceCatalog(
                loaded.places(),
                loaded.sky(),
                List.copyOf(all),
                loaded.main(),
                loaded.realms(),
                loaded.universeOf(),
                loaded.sourceOf());
        universeOf = now.universeOf();
        sourceOf = now.sourceOf();
        main = now.main();
        mods = byMod;
        byWorld = now.places().stream().collect(Collectors.toUnmodifiableMap(PlaceSheet::worldName, place -> place));
        bodies = now.sky().stream().collect(Collectors.toUnmodifiableMap(SkyBody::id, body -> body));
        problems = now.problems();
        realms = now.realms().stream().collect(Collectors.toUnmodifiableMap(Realm::id, realm -> realm));
        deathRealms = now.places().stream()
                .filter(place -> place.realmPlayersMayEnter().isPresent()
                        && place.realmDeath().orElse(false))
                .sorted(Comparator.comparingInt((PlaceSheet place) -> priorities.getOrDefault(place.id(), 0))
                        .reversed()
                        .thenComparing(PlaceSheet::id))
                .toList();
        return now;
    }

    /** The one the world was made for; while there is no world, the highest priority and then the alphabet. */
    private static Optional<Claim> winner(List<Claim> competing, Saved saved) {
        Comparator<Claim> order = Comparator.comparingInt((Claim claim) -> claim.priority)
                .reversed()
                .thenComparing(claim -> claim.modId)
                .thenComparing(claim -> claim.id);
        Optional<Claim> owner = saved.owner()
                .flatMap(known -> competing.stream()
                        .filter(claim -> claim.modId.equals(known.modId()) && claim.id.equals(known.placeId()))
                        .min(order));
        return owner.isPresent() || saved.world() ? owner : competing.stream().min(order);
    }

    private static String whyOff(String world, Saved saved, Optional<Claim> winner) {
        Optional<Owner> owner = saved.owner().filter(known -> saved.world());
        if (owner.isPresent()) {
            return "the world " + world + " was made for " + owner.get().placeId() + " of "
                    + owner.get().modId() + ", says its file " + WorldOwners.FILE;
        }
        return winner.map(won -> "the world name " + world + " is taken by " + won.id + " of " + won.modId)
                .orElse("there is already a world " + world + " that does not say whose it is: its folder has no file "
                        + WorldOwners.FILE + ", or a damaged one");
    }

    /** The claim of the place that is on now under this world name. */
    private Optional<Claim> on(List<Claim> competing, String world) {
        PlaceSheet now = byWorld.get(world);
        return competing.stream()
                .filter(claim -> now != null && claim.id.equals(now.id()) && claim.modId.equals(mods.get(now.id())))
                .findFirst();
    }

    private static String worldName(String id) {
        return id.replace(':', '_');
    }

    /**
     * Call before the world of this place is loaded or made.
     *
     * @throws IllegalStateException if the world belongs to another place, or this is not a place now
     */
    public synchronized void claimWorld(PlaceSheet place) {
        String modId = mods.get(place.id());
        // Every place of another mod has its mod noted, so a place without one is ours.
        if (get(place.id()).isEmpty()) {
            throw new IllegalStateException(place.id() + " is not a place at the moment");
        }
        Owner mine = new Owner(modId == null ? OURS : modId, place.id());
        Saved saved = owners.read(place.worldName());
        boolean theirs = saved.owner().isPresent()
                ? saved.world() && !saved.owner().get().equals(mine)
                : saved.world() && !mine.modId().equals(OURS);
        if (theirs) {
            throw new IllegalStateException("the world " + place.worldName() + " was not made for " + place.id()
                    + ", see the file " + WorldOwners.FILE + " in its folder");
        }
        source.freeze(place.id());
        owners.claim(place.worldName(), mine);
    }

    /** Returns the loaded problems plus standing problems, worked out fresh each time:
     *  for each realm in deathRealms whose standing is not in HelixCore's registered standings,
     *  one problem with that realm's file and id. Nothing when HelixCore is null or can't answer.
     *  The loaded problems field itself is never changed. */
    public List<PlaceCatalog.Problem> problems() {
        List<PlaceCatalog.Problem> result = new ArrayList<>(problems);
        if (helixCore != null) {
            Optional<Set<String>> registered = helixCore.registeredStandings();
            if (registered.isPresent()) {
                Set<String> registeredSet = registered.get();
                for (PlaceSheet sheet : deathRealms) {
                    sheet.realmDeathStanding().ifPresent(id -> {
                        if (!registeredSet.contains(id)) {
                            result.add(new PlaceCatalog.Problem(
                                    sheet.id().replace(':', '.') + ".json",
                                    "standing " + id + " is not registered with HelixCore",
                                    Optional.of(sheet.id())));
                        }
                    });
                }
            }
        }
        return result;
    }

    public Collection<PlaceSheet> all() {
        return byWorld.values().stream().filter(this::shown).toList();
    }

    public Optional<PlaceSheet> get(String id) {
        return byWorld.values().stream()
                .filter(place -> place.id().equals(id) && shown(place))
                .findFirst();
    }

    /** What is true of the server's main world. It is told, and changes nothing there: it is not one of the places. */
    public Optional<PlaceSheet> main() {
        return main;
    }

    public Collection<Realm> realms() {
        return realms.values();
    }

    public Optional<Realm> realm(String id) {
        return Optional.ofNullable(realms.get(id));
    }

    /** The own-land realms whose sheets take deaths, highest priority first then the id first in the alphabet.
     *  The caller decides whether the "Realms: the dead" setting allows it, and checks each sheet's standing limit. */
    public List<PlaceSheet> deathRealms() {
        return deathRealms;
    }

    /** Called by GhostModule once the HelixCore link is up, so that standing registration can be checked. */
    public void setHelixCore(HelixCoreOffers helixCore) {
        this.helixCore = helixCore;
    }

    /** The sun, planet or moon with this id. */
    public Optional<SkyBody> body(String id) {
        return Optional.ofNullable(bodies.get(id));
    }

    public Collection<SkyBody> bodies() {
        return bodies.values().stream().filter(body -> shown(body.id())).toList();
    }

    /**
     * Empty in worlds that are not a place of ours, and empty for the example realm while its setting is off. Another
     * universe stays known while it is off, so that whoever is there can still go back.
     */
    public Optional<PlaceSheet> in(String world) {
        return Optional.ofNullable(byWorld.get(world)).filter(place -> otherUniverse(place.id()) || shown(place));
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
