package net.ofatech.multiversaltale.application.place;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import net.ofatech.multiversaltale.application.room.Rooms;
import net.ofatech.multiversaltale.domain.event.StationClosed;
import net.ofatech.multiversaltale.domain.event.StationCreated;
import net.ofatech.multiversaltale.domain.event.StationTransferred;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.sky.Positions;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.model.station.HitNotes;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.model.station.StationGrid;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Combat;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.Purse;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.game.StationDeck;
import net.ofatech.multiversaltale.domain.ports.place.StationStore;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

/** Making, sharing and closing stations. Changes come one at a time; the record is the truth, the claim follows it. */
public final class Stations {

    static final String OPEN_SPACE = "multiversaltale:open_space";
    static final String ADMIN = "ofatech.multiversaltale.admin";

    /** How many spots with something on them one purchase passes by. */
    private static final int TRIES = 5;

    /** The height of every deck. */
    private static final int DECK_Y = 120;

    private final StationStore store;
    private final StationDeck deck;
    private final Purse purse;
    private final Places places;
    private final PlaceWorlds worlds;
    private final Permissions permissions;
    private final Log log;
    private final EventPublisher events;
    private final SpaceAreas areas;
    private final Set<PlayerId> making = ConcurrentHashMap.newKeySet();
    /** The stations whose claim does not match their record yet. */
    private final Set<String> behind = ConcurrentHashMap.newKeySet();

    private final Rooms rooms;
    private volatile Combat combat = player -> false;
    private volatile PlaceSettings settings;
    /** The claims that protect stations; null while no claim provider (such as ControlCore) is bound. */
    private volatile StationClaims claims;
    /** The hits that keep a station from changing while one is announced or running; null while not wired. */
    private volatile StationHits hits;

    public Stations(
            StationStore store,
            StationDeck deck,
            Purse purse,
            Places places,
            PlaceWorlds worlds,
            Permissions permissions,
            Log log,
            EventPublisher events,
            SpaceAreas areas,
            Rooms rooms) {
        this.store = store;
        this.deck = deck;
        this.purse = purse;
        this.places = places;
        this.worlds = worlds;
        this.permissions = permissions;
        this.log = log;
        this.events = events;
        this.areas = areas;
        this.rooms = rooms;
    }

    void use(Combat fights, PlaceSettings chosen, StationClaims claims) {
        use(fights, chosen, claims, null);
    }

    void use(Combat fights, PlaceSettings chosen, StationClaims claims, StationHits stationHits) {
        combat = fights;
        settings = chosen;
        this.claims = claims;
        hits = stationHits;
    }

    /** The open stations, oldest first. */
    public synchronized List<Station> all() {
        return store.all().stream()
                .filter(station -> station.state() == Station.State.OPEN)
                .sorted(Comparator.comparingInt(Station::spot))
                .toList();
    }

    /** The Places page uses ownership and membership, even for admins. */
    List<Station> openFor(PlayerId viewer) {
        return all().stream().filter(station -> station.has(viewer)).toList();
    }

    /** The open station whose claim covers this spot. */
    public Optional<Station> at(Spot spot) {
        String world = places.get(OPEN_SPACE).map(PlaceSheet::worldName).orElse(null);
        return !spot.world().equals(world)
                ? Optional.empty()
                : all().stream().filter(station -> covers(station, spot)).findFirst();
    }

    boolean mayVisit(PlayerId player, Station station) {
        return station.has(player) || manages(player, station);
    }

    boolean mayRespawn(PlayerId player, Spot landing) {
        return places.get(OPEN_SPACE)
                        .filter(space -> space.worldName().equals(landing.world()))
                        .isEmpty()
                || store.readable()
                        && store.all().stream()
                                .filter(station -> covers(station, landing))
                                .allMatch(
                                        station -> station.state() == Station.State.OPEN && mayVisit(player, station));
    }

    private static boolean covers(Station station, Spot spot) {
        return near(spot.x(), StationGrid.x(station.spot())) && near(spot.z(), StationGrid.z(station.spot()));
    }

    /** Within the 3 by 3 chunks of 32 blocks around the deck. */
    private static boolean near(double block, int middle) {
        return Math.abs(Math.floorDiv((int) Math.floor(block), 32) - Math.floorDiv(middle, 32)) <= 1;
    }

    /** Where to arrive: on top of the deck. Empty while open space is not there. */
    Optional<Spot> arrival(Station station) {
        return places.get(OPEN_SPACE)
                .map(space -> middle(space.worldName(), station.spot()))
                .map(deckAt -> new Spot(deckAt.world(), deckAt.x() + 0.5, deckAt.y() + 1, deckAt.z() + 0.5));
    }

    static Spot middle(String world, int spot) {
        return new Spot(world, StationGrid.x(spot), DECK_Y, StationGrid.z(spot));
    }

    private int limit() {
        PlaceSettings now = settings;
        return now == null ? 1 : now.stationLimit();
    }

    int iron() {
        PlaceSettings now = settings;
        return now == null ? 40 : now.stationIron();
    }

    int copper() {
        PlaceSettings now = settings;
        return now == null ? 20 : now.stationCopper();
    }

    boolean manages(PlayerId player, Station station) {
        return station.owner().equals(player) || permissions.has(player, ADMIN);
    }

    void remember(PlayerId player, String name) {
        store.remember(player, name);
    }

    Optional<String> nameOf(PlayerId player) {
        return store.name(player);
    }

    Optional<HitNotes> hitNotes(String station) {
        return store.hitNotes(station);
    }

    void note(String station, HitNotes notes) {
        store.note(station, notes);
    }

    /** A saved link to a star counts as none: the station stays where it counts as being that day. */
    synchronized void leaveStars(OpenSpace space, double day) {
        for (Station station : List.copyOf(store.all())) {
            if (station.state() != Station.State.MAKING && space.isStar(station.link())) {
                space.stationSpot(station.link(), day)
                        .ifPresent(spot -> store.save(station.following("", Optional.of(spot))));
            }
        }
    }

    /** The stations this player owns that count against their limit. */
    synchronized List<Station> owned(PlayerId player) {
        return store.all().stream()
                .filter(station -> station.owner().equals(player) && station.state() != Station.State.CLOSED)
                .toList();
    }

    boolean behind(String id) {
        return behind.contains(id);
    }

    /** Tries again every claim that could not follow its station. */
    synchronized void catchUp() {
        StationClaims now = claims;
        if (now == null || behind.isEmpty() || !now.working()) {
            return;
        }
        store.all().stream().filter(station -> behind.contains(station.id())).forEach(this::follow);
    }

    private boolean follow(Station station) {
        StationClaims now = claims;
        boolean kept = now != null && now.keep(station);
        if (kept) {
            behind.remove(station.id());
        } else {
            behind.add(station.id());
        }
        return kept;
    }

    /** From the thread of the player's world. */
    CompletableFuture<Result<Station>> create(PlayerId player, String name) {
        if (!making.add(player)) {
            return done(no("Busy", "Your station is still being made"));
        }
        CompletableFuture<Result<Station>> made;
        try {
            made = start(player, name.strip());
        } catch (RuntimeException e) {
            made = CompletableFuture.failedFuture(e);
        }
        return made.exceptionally(error -> {
                    log.error("A station could not be made", error);
                    return no("Failed", "The station could not be made");
                })
                .whenComplete((result, error) -> making.remove(player));
    }

    private CompletableFuture<Result<Station>> start(PlayerId player, String name) {
        Optional<PlaceSheet> space = places.get(OPEN_SPACE);
        PlaceSettings chosen = settings;
        if (space.isEmpty()) {
            return done(no("Unavailable", "Open space is not there"));
        }
        if (!Travel.mayTravel(places, permissions, player, OPEN_SPACE)) {
            return done(no("NotAllowed", "You may not travel to open space"));
        }
        if (combat.fighting(player) && (chosen == null || !chosen.travelInFights())) {
            return done(no("InFight", "Not during a fight"));
        }
        if (!store.readable()) {
            return done(no("Unreadable", "The stations file cannot be read"));
        }
        StationClaims now = claims;
        if (now == null || !now.working()) {
            return done(no("Claims", "Land claims are not working"));
        }
        if (!validName(name)) {
            return done(no("BadName", "A name has 1 to 32 letters"));
        }
        if (owned(player).size() >= limit()) {
            return done(no("Limit", "You have as many stations as you can have"));
        }
        int iron = iron();
        int copper = copper();
        PlaceSheet place = space.get();
        // Read here: what follows may run away from the thread of the player's world.
        // On the deck of a station that stays still, the nearest body to where that one stays.
        // On the deck of a micro-planet, the nearest body to where its lane stands today.
        String link = areas.linkFor(player, spot -> {
            Optional<Station> deck = at(spot);
            if (deck.isEmpty()) {
                return Optional.empty();
            }
            Station deckOf = deck.get();
            if (deckOf.lane().isPresent()) {
                return areas.day()
                        .flatMap(day -> areas.space()
                                .flatMap(osp -> SpaceAreas.inLane(osp, deckOf, day)
                                        .flatMap(laneSpot -> osp.nearest(laneSpot, day))));
            }
            Optional<String> stillLink = deckOf.still()
                    .flatMap(still ->
                            areas.day().flatMap(day -> areas.space().flatMap(all -> all.nearest(still, day))));
            return stillLink.isPresent()
                    ? stillLink
                    : Optional.of(deckOf.link().isEmpty() ? OpenSpace.HOME : deckOf.link());
        });
        return purse.has(player, iron, copper)
                .thenCompose(carried -> carried
                        ? worlds.open(place)
                                .thenCompose(ready -> ready
                                        ? build(player, name, link, place.worldName(), iron, copper, 1)
                                        : done(no("Unavailable", "Open space cannot open")))
                        : done(no("Price", "You do not carry the price")));
    }

    private CompletableFuture<Result<Station>> build(
            PlayerId player, String name, String link, String world, int iron, int copper, int attempt) {
        // The first spot is saved as taken at once; the ones after it go with the station's own record.
        OptionalInt spot =
                attempt == 1 ? store.takeSpot(areas::stationFits) : OptionalInt.of(store.skipSpot(areas::stationFits));
        if (spot.isPresent() && spot.getAsInt() == StationStore.FULL) {
            return done(no("NoRoom", "There is no room for another station"));
        }
        Station unfinished = spot.isEmpty()
                ? null
                : new Station(
                        UUID.randomUUID().toString(),
                        spot.getAsInt(),
                        name,
                        player,
                        Set.of(),
                        Station.State.MAKING,
                        "",
                        link);
        // Following the Sun is staying still: it does not move.
        if (unfinished != null && link.equals(Positions.SUN)) {
            Optional<Vec> still =
                    areas.day().flatMap(day -> areas.space().flatMap(space -> space.stationSpot(link, day)));
            if (still.isPresent()) {
                unfinished = unfinished.following("", still);
            }
        }
        if (unfinished == null || !store.save(unfinished)) {
            return done(no("NotSaved", "The station could not be saved"));
        }
        Station made = unfinished;
        Spot middle = middle(world, made.spot());
        StationClaims now = claims;
        Optional<String> claim =
                now == null ? Optional.empty() : now.create(name, world, (int) middle.x(), (int) middle.z());
        if (claim.isEmpty()) {
            store.remove(made.id());
            return done(claimRefused());
        }
        Station claimed = made.claimed(claim.get());
        Station open = claimed.withState(Station.State.OPEN);
        if (!store.save(claimed)) {
            return undo(claimed, middle, false, no("NotSaved", "The station could not be saved"));
        }
        AtomicBoolean placed = new AtomicBoolean();
        return deck.place(middle)
                .thenCompose(outcome -> {
                    if (outcome == StationDeck.Outcome.TAKEN) {
                        if (!drop(claimed) || attempt == TRIES) {
                            return done(no("NoClearSpot", "Something is built where the station would go"));
                        }
                        return build(player, name, link, world, iron, copper, attempt + 1);
                    }
                    if (outcome != StationDeck.Outcome.PLACED) {
                        return undo(claimed, middle, false, no("Failed", "The deck could not be placed"));
                    }
                    placed.set(true);
                    if (now == null || !now.keep(open)) {
                        return undo(claimed, middle, true, claimRefused());
                    }
                    return purse.take(player, iron, copper).thenCompose(paid -> {
                        if (!paid) {
                            return undo(claimed, middle, true, no("Price", "You do not carry the price"));
                        }
                        if (!store.save(open)) {
                            log.warn("Player " + player.value() + " paid for station " + open.id()
                                    + ", which could not be saved as finished; give the price back by hand");
                            return undo(claimed, middle, true, no("NotSaved", "The station could not be saved"));
                        }
                        events.announce(new StationCreated(open.id(), player));
                        return done(Result.success(open));
                    });
                })
                .exceptionallyCompose(error -> {
                    log.error("A station could not be made", error);
                    return undo(claimed, middle, placed.get(), no("Failed", "The station could not be made"));
                });
    }

    private CompletableFuture<Result<Station>> undo(Station station, Spot middle, boolean placed, Result<Station> why) {
        CompletableFuture<Void> cleared = placed ? deck.remove(middle) : CompletableFuture.completedFuture(null);
        return cleared.exceptionally(error -> {
                    log.error("The deck of an unfinished station stays at " + middle, error);
                    return null;
                })
                .thenApply(removed -> {
                    drop(station);
                    return why;
                });
    }

    /** A record that cannot lose its claim stays, to be tried again at the next start. */
    private synchronized boolean drop(Station station) {
        StationClaims now = claims;
        if (station.claim().isEmpty() || (now != null && now.release(station.claim()))) {
            return store.remove(station.id());
        }
        log.warn("The claim of the unfinished station " + station.id() + " could not be released yet");
        return false;
    }

    /** At start: removes what a crash left half made and makes every claim match its station. */
    synchronized void recover() {
        StationClaims now = claims;
        if (now == null || !now.working()) {
            return;
        }
        Optional<String> world = places.get(OPEN_SPACE).map(PlaceSheet::worldName);
        for (Station station : store.all()) {
            if (station.state() != Station.State.MAKING) {
                follow(station);
            } else if (world.isPresent()) {
                Spot middle = middle(world.get(), station.spot());
                Station known = station.claim().isEmpty()
                        ? now.find(station.name(), world.get(), (int) middle.x(), (int) middle.z())
                                .map(station::claimed)
                                .orElse(station)
                        : station;
                log.warn("Station " + station.id() + " of player "
                        + station.owner().value()
                        + " was left half made and is removed; check whether they paid. Any of"
                        + " its deck that was placed stays at " + (int) middle.x() + " " + (int) middle.y() + " "
                        + (int) middle.z() + " in " + world.get());
                drop(known);
            }
        }
    }

    synchronized Result<Station> rename(PlayerId actor, String id, String name) {
        String clean = name.strip();
        return change(
                actor,
                id,
                station -> validName(clean)
                        ? Result.success(station.named(clean))
                        : no("BadName", "A name has 1 to 32 letters"));
    }

    synchronized Result<Station> invite(PlayerId actor, String id, PlayerId who) {
        return change(actor, id, true, station -> {
            if (station.has(who)) {
                return no("Already", "They are a member already");
            }
            return station.members().size() >= Station.MOST_MEMBERS
                    ? no("Full", "A station has at most " + Station.MOST_MEMBERS + " members")
                    : Result.success(station.with(who));
        });
    }

    /** A member may also take themselves out. */
    synchronized Result<Station> remove(PlayerId actor, String id, PlayerId who) {
        return change(
                actor.equals(who) ? null : actor,
                id,
                station -> station.members().contains(who)
                        ? Result.success(station.without(who))
                        : no("NotMember", "They are not a member"));
    }

    synchronized Result<Station> handOver(PlayerId actor, String id, PlayerId who) {
        Result<Station> handed = change(actor, id, true, station -> {
            if (!station.members().contains(who)) {
                return no("NotMember", "Invite them first");
            }
            return owned(who).size() >= limit()
                    ? no("Limit", "They have as many stations as they can have")
                    : Result.success(station.handedTo(who));
        });
        if (handed.isSuccess()) {
            events.announce(new StationTransferred(id, who));
        }
        return handed;
    }

    /** A change of what the station follows, by its owner or an admin. */
    synchronized Result<Station> follow(PlayerId actor, String id, Function<Station, Result<Station>> to) {
        return change(Objects.requireNonNull(actor), id, to::apply);
    }

    /** The open station with this id, for its owner or an admin. */
    Result<Station> managed(PlayerId actor, String id) {
        Optional<Station> found =
                all().stream().filter(station -> station.id().equals(id)).findFirst();
        if (found.isEmpty()) {
            return no("Unknown", "There is no such station");
        }
        return manages(actor, found.get())
                ? Result.success(found.get())
                : no("NotYours", "Only the owner and admins can do that");
    }

    /** No block and no item is touched, and the land stays claimed. */
    synchronized Result<Station> close(PlayerId actor, String id) {
        List<Station> left = new ArrayList<>();
        Result<Station> closed = change(actor, id, false, left, station -> {
            if (station.microPlanet() && !leave(station, left)) {
                return no("Unavailable", "Nobody knows where the lanes are");
            }
            return Result.success(station.withState(Station.State.CLOSED));
        });
        if (closed.isSuccess()) {
            events.announce(new StationClosed(id, closed.value().owner()));
        }
        return closed;
    }

    /**
     * Makes the station a micro-planet in the chosen lane. The lane is saved on the station; its old link and still
     * spot do not survive, and it moves in its lane from now on. {@link Rooms#stationAir} is asked on the calling
     * thread, so the caller must be on the thread of the station's world (open space). No page action, command or API
     * reaches this yet; only tests call it.
     *
     * @param laneId the id of an offered lane; refused when it is not offered or is already taken
     */
    synchronized Result<Station> make(PlayerId actor, String id, String laneId) {
        return change(actor, id, false, station -> {
            if (station.microPlanet()) {
                return no("Already", "It is a micro-planet already");
            }
            if (hits != null && hits.held(station)) {
                return no("Locked", "Not during a hit or in the day before one");
            }
            String world = places.get(OPEN_SPACE).map(PlaceSheet::worldName).orElse(null);
            if (world == null) {
                return no("UnknownAir", "The air of that station is not known yet");
            }
            OptionalInt air = rooms.stationAir(middle(world, station.spot()));
            if (air.isEmpty()) {
                return no("UnknownAir", "The air of that station is not known yet");
            }
            int need = settings == null ? 30_000 : settings.microPlanetAir();
            if (air.getAsInt() < need) {
                return no("NotEnoughAir", "It holds " + air.getAsInt() + " blocks of air, " + need + " are needed");
            }
            Optional<OpenSpace> space = areas == null ? Optional.empty() : areas.space();
            if (space.isEmpty()) {
                return no("Unavailable", "Nobody knows where the lanes are");
            }
            Optional<OpenSpace.Lane> lane = space.get().lanes().stream()
                    .filter(offered -> offered.id().equals(laneId))
                    .findFirst();
            if (lane.isEmpty()) {
                return no("NoSuchLane", "That lane is not offered");
            }
            if (taken(space.get(), lane.get())) {
                return no("LaneTaken", "That lane is already taken");
            }
            return Result.success(station.following("", Optional.empty())
                    .withLane(laneId, OptionalDouble.of(lane.get().distanceKm()))
                    .withMicroPlanet(true)
                    .withShrinkSeconds(0));
        });
    }

    /** Returns the station to an ordinary station at its current spot. Only tests call this yet. */
    synchronized Result<Station> undo(PlayerId actor, String id) {
        List<Station> left = new ArrayList<>();
        return change(actor, id, false, left, station -> {
            if (!station.microPlanet()) {
                return no("None", "It is not a micro-planet");
            }
            Optional<Vec> at = currentSpot(station);
            if (at.isEmpty() || !leave(station, left)) {
                return no("Unavailable", "Nobody knows where the lanes are");
            }
            // Back to "none" at where it is at that moment, then it stays still there.
            return Result.success(station.following("", at)
                    .withLane(null, OptionalDouble.empty())
                    .withMicroPlanet(false)
                    .withShrinkSeconds(0));
        });
    }

    /** Persist a record the shrink task changed; no actor and no claim check. */
    synchronized void saveStation(Station station) {
        store.save(station);
    }

    /**
     * Read the open micro-planet with this id and apply one shrink tick to it, atomically with respect to station
     * changes (rename, member, close, undo) on another thread. Returns null when the station is no longer an open
     * micro-planet or when the shrink undo was refused and must be retried.
     */
    synchronized StationShrink.Applied applyShrink(
            String id, String world, long added, int threshold, long limitSeconds) {
        Optional<Station> found = store.all().stream()
                .filter(station ->
                        station.id().equals(id) && station.state() == Station.State.OPEN && station.microPlanet())
                .findFirst();
        if (found.isEmpty()) {
            return null;
        }
        Station station = found.get();
        OptionalInt air = rooms.stationAir(Stations.middle(world, station.spot()));
        Station next = station;
        boolean warnStart = false;
        if (air.isPresent()) {
            boolean underHalf = 2 * air.getAsInt() < threshold;
            if (underHalf) {
                warnStart = station.shrinkSeconds() == 0;
                next = next.withShrinkSeconds(station.shrinkSeconds() + added);
            } else if (station.shrinkSeconds() != 0) {
                next = next.withShrinkSeconds(0);
            }
        }
        // Unknown air (unloaded land / unknown Air Maker): neither adds nor resets; never shrinks.
        if (next.shrinkSeconds() >= limitSeconds) {
            Result<Station> undone = undo(null, station.id());
            if (undone.isFailure()) {
                // Refused (sky/day unknown, or cannot save): leave everything, retry at the next check.
                return null;
            }
            return new StationShrink.Applied(false, true, undone.value());
        }
        if (!next.equals(station)) {
            saveStation(next);
        }
        return new StationShrink.Applied(warnStart, false, next);
    }

    /** The open micro-planet with this id, which others may follow. */
    Optional<Station> microPlanet(String id) {
        return store.all().stream()
                .filter(station -> station.id().equals(id) && station.state() == Station.State.OPEN)
                .filter(station -> station.microPlanet() && station.lane().isPresent())
                .findFirst();
    }

    /**
     * Every station following this micro-planet, stopped where it is now. False if nobody knows where one is, so that
     * nothing may change.
     */
    private boolean leave(Station planet, List<Station> left) {
        for (Station follower : store.all()) {
            if (!follower.link().equals(planet.id())) {
                continue;
            }
            Optional<Vec> at = currentSpot(follower);
            if (at.isEmpty()) {
                return false;
            }
            left.add(follower.following("", at).withLane(null, OptionalDouble.empty()));
        }
        return true;
    }

    /** Whether another open micro-planet already takes this lane. A closed one keeps no lane. */
    private boolean taken(OpenSpace space, OpenSpace.Lane lane) {
        return store.all().stream()
                .filter(station -> station.state() == Station.State.OPEN)
                .filter(Station::microPlanet)
                .anyMatch(station -> station.lane().map(lane.id()::equals).orElse(false)
                        // Its sheets may have changed under that name since it was made.
                        || station.laneKm().isPresent()
                                && space.sameLane(
                                        lane.distanceKm(), station.laneKm().getAsDouble()));
    }

    /** Where a station in a lane is at the current moment. */
    private Optional<Vec> currentSpot(Station station) {
        if (areas == null || station.lane().isEmpty()) {
            return Optional.empty();
        }
        Optional<Double> day = areas.day();
        Optional<OpenSpace> space = areas.space();
        if (day.isEmpty() || space.isEmpty()) {
            return Optional.empty();
        }
        return SpaceAreas.inLane(space.get(), station, day.get());
    }

    private interface Change {
        Result<Station> of(Station station);
    }

    private Result<Station> change(PlayerId actor, String id, Change change) {
        return change(actor, id, false, change);
    }

    /**
     * A null actor was already checked. A change that grants access is undone if the claim refuses it; any other
     * stays, so that a member can still be removed, and the claim catches up later.
     */
    private Result<Station> change(PlayerId actor, String id, boolean grants, Change change) {
        return change(actor, id, grants, List.of(), change);
    }

    /** @param also other stations the change touches, saved in the same write; the change may fill it */
    private Result<Station> change(PlayerId actor, String id, boolean grants, List<Station> also, Change change) {
        if (!store.readable()) {
            return no("Unreadable", "The stations file cannot be read");
        }
        Optional<Station> found = store.all().stream()
                .filter(station -> station.id().equals(id) && station.state() == Station.State.OPEN)
                .findFirst();
        if (found.isEmpty()) {
            return no("Unknown", "There is no such station");
        }
        if (actor != null && !found.get().owner().equals(actor) && !permissions.has(actor, ADMIN)) {
            return no("NotYours", "Only the owner and admins can do that");
        }
        StationClaims now = claims;
        if (now == null || !now.working()) {
            return no("Claims", "Land claims are not working");
        }
        Result<Station> next = change.of(found.get());
        if (next.isFailure()) {
            return next;
        }
        List<Station> saved = new ArrayList<>(also);
        saved.add(next.value());
        if (!store.saveAll(saved)) {
            return no("NotSaved", "The station could not be saved");
        }
        if (!follow(next.value())) {
            log.warn("The claim of station " + id + " could not be changed; it is tried again");
            if (grants) {
                store.save(found.get());
                follow(found.get());
                return claimRefused();
            }
        }
        return next;
    }

    private static <T> Result<T> claimRefused() {
        return no("ClaimRefused", "Land claims refused it");
    }

    private static boolean validName(String name) {
        return !name.isEmpty()
                && name.length() <= Station.MAX_NAME
                && name.chars().noneMatch(Character::isISOControl);
    }

    private static <T> Result<T> no(String code, String description) {
        return Result.failure(Error.conflict("Station." + code, description));
    }

    private static <T> CompletableFuture<T> done(T value) {
        return CompletableFuture.completedFuture(value);
    }
}
