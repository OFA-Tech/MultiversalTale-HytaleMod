package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.api.RealmsApi.Entered;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.ghost.GhostModule;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.RealmEntering;
import net.ofatech.multiversaltale.domain.event.RealmLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.ActGuards;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.RealmPortals;
import net.ofatech.multiversaltale.domain.ports.game.RealmViews;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;

/** Which realm each player is in: a layer of the world they stand in, kept over a rejoin. And who watches one. */
@AutoService(FeatureModule.class)
public final class RealmModule implements FeatureModule {

    static final String ADMIN = "ofatech.multiversaltale.admin";

    private static final String KEPT = "r:";

    private final Places places;
    private final PlacesModule page;
    private final Bodies bodies;
    private final Movers movers;
    private final SkyWorlds worlds;
    private final Permissions permissions;
    private final Translations translations;
    private final Messenger messenger;
    private final EventAsker entering;
    private final EventPublisher events;
    private final Scheduler scheduler;
    private final RealmViews views;
    private final RealmPortals portals;
    private final GhostModule ghosts;

    /** The realm's id, or empty text. */
    private final Kept<String> kept = new Kept<>(
            "realm",
            "",
            realm -> realm.isEmpty() ? Map.of() : Map.of(KEPT + realm, 1.0),
            found -> found.keySet().stream()
                    .filter(name -> name.startsWith(KEPT))
                    .map(name -> name.substring(KEPT.length()))
                    .findFirst()
                    .orElse(""));

    /** Who has heard why their hands are held, in the realm they are in now. */
    private final Set<PlayerId> told = ConcurrentHashMap.newKeySet();

    /** A realm someone watches from outside; by right, or because another mod said so. Not kept over a rejoin. */
    private record Watch(String realm, boolean byRight) {}

    private final Map<PlayerId, Watch> watching = new ConcurrentHashMap<>();

    private Subscription goneOffline = () -> {};
    private Subscription holding = () -> {};
    private Subscription teleports = () -> {};

    public RealmModule(
            Places places,
            PlacesModule page,
            Bodies bodies,
            Movers movers,
            SkyWorlds worlds,
            Permissions permissions,
            Translations translations,
            Messenger messenger,
            EventAsker entering,
            EventPublisher events,
            Scheduler scheduler,
            RealmViews views,
            RealmPortals portals,
            GhostModule ghosts) {
        this.places = places;
        this.page = page;
        this.bodies = bodies;
        this.movers = movers;
        this.worlds = worlds;
        this.permissions = permissions;
        this.translations = translations;
        this.messenger = messenger;
        this.entering = entering;
        this.events = events;
        this.scheduler = scheduler;
        this.views = views;
        this.portals = portals;
        this.ghosts = ghosts;
    }

    @Override
    public void setup(ModuleContext context) {
        page.realms(this);
        portals.onEnterRealm((player, id, spot) -> page.enterRealmPortal(player, id, spot));
        portals.onLeaveRealm((player, spot) -> page.leaveRealmBlock(player, spot));
        bodies.everySecond(this::turn);
        bodies.onRevived(this::revived);
        goneOffline = context.events().subscribe(PlayerLeft.class, event -> {
            told.remove(event.player().id());
            watching.remove(event.player().id());
            kept.leave(event.player().id());
        });
        ghosts.setInLayer(
                death -> layer(kept.get(death.player()), death.at().world()).isPresent());
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlayerKeep.class).ifPresent(kept::store);
        views.separate(this::perceives);
        // The way out is all of /realm: ControlCore tells commands apart, not their words. The command does that.
        context.capabilities()
                .find(ActGuards.class)
                .ifPresent(
                        found -> holding = found.guard(this::isWatching, "multiversaltale.realm.watch_held", "realm"));
        context.capabilities()
                .find(TeleportRequests.class)
                .ifPresent(found -> teleports = found.guard(new TeleportRequests.Rule() {
                    @Override
                    public boolean mayTravel(PlayerId traveller, PlayerId other, String from, String to) {
                        return !isWatching(traveller) && !isWatching(other) && sameLayer(traveller, other, from, to);
                    }

                    /** None: a reason would tell where the other one is. */
                    @Override
                    public Optional<String> reasonFor(PlayerId traveller, String from) {
                        return Optional.empty();
                    }
                }));
        views.keepHandsOff(new RealmViews.Hands() {
            @Override
            public boolean barred(PlayerId player, String world) {
                return watched(player, world).isPresent()
                        || layer(kept.get(player), world)
                                .filter(found -> !found.useBlocks())
                                .isPresent();
            }

            @Override
            public boolean onlyWatches(PlayerId player, String world) {
                return watched(player, world).isPresent();
            }

            @Override
            public void refused(PlayerId player) {
                if (told.add(player)) {
                    messenger.send(player, said(player, isWatching(player) ? "watch_held" : "hands_off"));
                }
            }
        });
    }

    /** Everyone still here goes back to the normal layer; who left before keeps theirs. */
    @Override
    public void shutdown() {
        goneOffline.close();
        teleports.close();
        holding.close();
        watching.clear();
        kept.known().forEach(player -> kept.put(player, ""));
        kept.save();
        views.together();
    }

    /**
     * The one question of every channel: may {@code actor} see, hear or hit {@code target}? Layers separate only
     * two who stand in the same world, so a realm counts only there, as they stand now. Whoever
     * is not known yet (no world, or their realm not read) is perceived: seen for a moment in the wrong layer is
     * better than invisible for good. A watcher sees into the realm they watch and is never seen, read or hit from
     * inside one; nobody at all reads or hears them.
     */
    boolean perceives(Realm.Channel channel, PlayerId actor, String actorWorld, PlayerId target, String targetWorld) {
        if (actorWorld != null && actorWorld.equals(targetWorld)) {
            if (watched(target, targetWorld).isPresent()) {
                return switch (channel) {
                    case CHAT, VOICE -> false;
                    case SEEING, HITTING ->
                        kept.loaded(actor).flatMap(id -> layer(id, actorWorld)).isEmpty();
                };
            }
            Optional<Realm> watched = watched(actor, actorWorld);
            if (watched.isPresent() && channel == Realm.Channel.HITTING) {
                return false;
            }
            if (watched.isPresent()
                    && channel == Realm.Channel.SEEING
                    && kept.loaded(target).flatMap(id -> layer(id, targetWorld)).equals(watched)) {
                return true;
            }
        }
        Optional<String> mine = kept.loaded(actor);
        Optional<String> theirs = kept.loaded(target);
        if (actorWorld == null || !actorWorld.equals(targetWorld) || mine.isEmpty() || theirs.isEmpty()) {
            return true;
        }
        return Realm.reaches(channel, layer(mine.get(), actorWorld), layer(theirs.get(), targetWorld));
    }

    /** Nobody is brought from one layer into another. */
    private boolean sameLayer(PlayerId traveller, PlayerId other, String from, String to) {
        return layer(kept.get(traveller), from).equals(layer(kept.get(other), to));
    }

    private Optional<Realm> layer(String id, String world) {
        return places.realm(id)
                .filter(found -> worldOf(found).map(world::equals).orElse(false));
    }

    /** The realm this player watches, where they stand in its world. */
    private Optional<Realm> watched(PlayerId player, String world) {
        return Optional.ofNullable(watching.get(player)).flatMap(watch -> layer(watch.realm(), world));
    }

    boolean isWatching(PlayerId player) {
        return watching.containsKey(player);
    }

    boolean mayWatch(PlayerId player, Realm realm) {
        return realm.watchers().contains(player) || permissions.has(player, ADMIN);
    }

    Optional<String> of(PlayerId player) {
        return layerOf(player).or(() -> ownLandAt(player).map(PlaceSheet::id));
    }

    Optional<String> layerOf(PlayerId player) {
        return Optional.of(kept.get(player)).filter(realm -> !realm.isEmpty());
    }

    Optional<PlaceSheet> ownLand(String id) {
        return places.get(id).filter(place -> place.realmPlayersMayEnter().isPresent());
    }

    private Optional<PlaceSheet> ownLandAt(PlayerId player) {
        return movers.feet(player)
                .flatMap(feet -> places.in(feet.world()))
                .filter(place -> place.realmPlayersMayEnter().isPresent());
    }

    boolean onOwnLand(PlayerId player) {
        return movers.feet(player)
                .filter(feet -> page.onOwnLand(player, feet.world()))
                .isPresent();
    }

    boolean exitOnly(PlayerId player) {
        return page.realmExitOnly(player);
    }

    boolean mayEnter(PlayerId player, PlaceSheet place) {
        return place.realmPlayersMayEnter().orElse(false) || permissions.has(player, ADMIN);
    }

    String askToEnter(PlayerId player, String id) {
        return ownLand(id)
                .map(place -> page.enterOwnLand(player, place))
                .orElseGet(() -> answer(player, ask(player, id)));
    }

    String askToLeave(PlayerId player) {
        return (layerOf(player).isEmpty() || exitOnly(player)) && onOwnLand(player)
                ? page.leaveOwnLandWithReply(player)
                : said(player, leave(player) ? "back" : "none");
    }

    List<String> offered(PlayerId player, String world) {
        return java.util.stream.Stream.concat(
                        in(world).stream().map(Realm::id),
                        places.all().stream()
                                .filter(place -> place.realmPlayersMayEnter().isPresent() && mayEnter(player, place))
                                .map(PlaceSheet::id))
                .sorted()
                .toList();
    }

    /** At the player's own wish: by command or the Places page. */
    Entered ask(PlayerId player, String id) {
        if (isWatching(player)) {
            return Entered.WATCHING;
        }
        boolean allowed = places.realm(id).map(Realm::playersMayEnter).orElse(true);
        return enter(player, id, allowed || permissions.has(player, ADMIN));
    }

    Entered enter(PlayerId player, String id) {
        if (ownLand(id).isPresent()) {
            TripEnd end = page.enterOwnLandFor(player, id).getNow(null);
            if (end == null || end == TripEnd.ARRIVED) {
                return Entered.OK;
            }
            return switch (end) {
                case UNKNOWN_PLACE -> Entered.UNKNOWN;
                case LEFT -> Entered.NOT_ONLINE;
                case ALREADY_THERE -> Entered.ALREADY;
                case WATCHING -> Entered.WATCHING;
                default -> Entered.REFUSED;
            };
        }
        return enter(player, id, true);
    }

    private Entered enter(PlayerId player, String id, boolean allowed) {
        Realm realm = places.realm(id).orElse(null);
        if (realm == null) {
            return Entered.UNKNOWN;
        }
        if (!allowed) {
            return Entered.CLOSED;
        }
        String world = movers.feet(player).map(feet -> feet.world()).orElse(null);
        if (world == null) {
            return Entered.NOT_ONLINE;
        }
        if (!worldOf(realm).map(world::equals).orElse(false)) {
            return Entered.OTHER_WORLD;
        }
        if (kept.get(player).equals(id)) {
            return Entered.ALREADY;
        }
        if (entering.cancelledNow(RealmEntering.class, () -> new RealmEntering(player, id), RealmEntering::cancelled)) {
            return Entered.REFUSED;
        }
        unwatch(player);
        leaveLayer(player);
        keep(player, id);
        messenger.send(player, said(player, "entered").replace("{realm}", name(player, realm)));
        return Entered.OK;
    }

    boolean leave(PlayerId player) {
        if (leaveLayer(player)) {
            return true;
        }
        return onOwnLand(player) && page.leaveOwnLand(player).getNow(TripEnd.ARRIVED) == TripEnd.ARRIVED;
    }

    synchronized void leftWorld(PlayerId player, String world) {
        String id = kept.get(player);
        if (!id.isEmpty() && layer(id, world).isEmpty()) {
            leaveLayer(player);
        }
    }

    synchronized boolean leaveLayer(PlayerId player) {
        String was = kept.get(player);
        if (was.isEmpty()) {
            return false;
        }
        keep(player, "");
        // Not on the caller's thread, which may be a world's: listeners are other mods' code.
        scheduler.runLater(Duration.ZERO, () -> events.publish(new RealmLeft(player, was)));
        return true;
    }

    private synchronized void keep(PlayerId player, String realm) {
        kept.put(player, realm);
        kept.write(player);
        told.remove(player);
        views.update();
    }

    /** The world's name; empty while there is no such world. */
    private Optional<String> worldOf(Realm realm) {
        return realm.world().equals(SkyEvent.MAIN_WORLD)
                ? worlds.main()
                : places.get(realm.world()).map(PlaceSheet::worldName);
    }

    /** Out of a realm that is gone or broken, of another world than its own, and at death. */
    private void turn(LivingBody body) {
        PlayerId player = body.player();
        Watch watch = watching.get(player);
        boolean done = watch != null
                && layer(watch.realm(), body.head().world())
                        .filter(found -> !watch.byRight() || mayWatch(player, found))
                        .isEmpty();
        if (done && unwatch(player)) {
            messenger.send(player, said(player, "unwatched"));
        }
        String id = kept.get(player);
        boolean out = !id.isEmpty()
                && layer(id, body.head().world())
                        .filter(found -> !body.dead() || found.stayOnDeath())
                        .isEmpty();
        if (out && leaveLayer(player)) {
            messenger.send(player, said(player, "left"));
        }
        views.update(player);
    }

    /** A respawn can be quicker than a turn. */
    void revived(PlayerId player) {
        boolean stays = places.realm(kept.get(player)).map(Realm::stayOnDeath).orElse(false);
        if (!stays && leaveLayer(player)) {
            messenger.send(player, said(player, "left"));
        }
    }

    /** Another mod's watcher: it decides who may. */
    Entered watch(PlayerId player, String id) {
        return watch(player, id, false);
    }

    /** At the player's own wish: by command or the Places page. */
    Entered askWatch(PlayerId player, String id) {
        Realm realm = places.realm(id).orElse(null);
        if (realm != null && !mayWatch(player, realm)) {
            return Entered.CLOSED;
        }
        if (isWatching(player)) {
            return Entered.WATCHING;
        }
        return watch(player, id, true);
    }

    private Entered watch(PlayerId player, String id, boolean byRight) {
        if (ownLand(id).isPresent()) {
            return Entered.OTHER_WORLD;
        }
        Realm realm = places.realm(id).orElse(null);
        if (realm == null) {
            return Entered.UNKNOWN;
        }
        String world = movers.feet(player).map(feet -> feet.world()).orElse(null);
        if (world == null) {
            return Entered.NOT_ONLINE;
        }
        if (!worldOf(realm).map(world::equals).orElse(false)) {
            return Entered.OTHER_WORLD;
        }
        if (!kept.get(player).isEmpty()) {
            return Entered.INSIDE;
        }
        Watch was = watching.put(player, new Watch(id, byRight));
        if (was != null && was.realm().equals(id)) {
            return Entered.ALREADY;
        }
        told.remove(player);
        views.update();
        messenger.send(player, said(player, "watch_started").replace("{realm}", name(player, realm)));
        return Entered.OK;
    }

    boolean unwatch(PlayerId player) {
        if (watching.remove(player) == null) {
            return false;
        }
        told.remove(player);
        views.update();
        return true;
    }

    Optional<String> watching(PlayerId player) {
        return Optional.ofNullable(watching.get(player)).map(Watch::realm);
    }

    /** The realms of the world with this name. */
    List<Realm> in(String world) {
        return places.realms().stream()
                .filter(realm -> worldOf(realm).map(world::equals).orElse(false))
                .toList();
    }

    String name(PlayerId player, Realm realm) {
        return translations.text(player, realm.name());
    }

    /** The answer to a wish to enter. */
    String answer(PlayerId player, Entered entered) {
        return said(player, entered.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** The answer to a wish to watch. */
    String watchAnswer(PlayerId player, Entered entered) {
        return switch (entered) {
            case OK -> said(player, "watch_ok");
            case CLOSED -> said(player, "watch_closed");
            default -> answer(player, entered);
        };
    }

    String askToWatch(PlayerId player, String id) {
        return ownLand(id).isPresent() ? said(player, "watch_own_land") : watchAnswer(player, askWatch(player, id));
    }

    String said(PlayerId player, String key) {
        return translations.text(player, "multiversaltale.realm." + key);
    }
}
