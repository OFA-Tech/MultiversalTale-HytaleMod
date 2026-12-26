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
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.RealmEntering;
import net.ofatech.multiversaltale.domain.event.RealmLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Realm;
import net.ofatech.multiversaltale.domain.model.sky.SkyEvent;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.RealmViews;
import net.ofatech.multiversaltale.domain.ports.game.Scheduler;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;

/** Which realm each player is in: a layer of the world they stand in. Kept over a rejoin. */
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

    private Subscription goneOffline = () -> {};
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
            RealmViews views) {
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
    }

    @Override
    public void setup(ModuleContext context) {
        page.realms(this);
        bodies.everySecond(this::turn);
        bodies.onRevived(this::revived);
        goneOffline = context.events().subscribe(PlayerLeft.class, event -> {
            told.remove(event.player().id());
            kept.leave(event.player().id());
        });
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlayerKeep.class).ifPresent(kept::store);
        views.separate(this::perceives);
        context.capabilities()
                .find(TeleportRequests.class)
                .ifPresent(found -> teleports = found.guard(new TeleportRequests.Rule() {
                    @Override
                    public boolean mayTravel(PlayerId traveller, PlayerId other, String from, String to) {
                        return sameLayer(traveller, other, from, to);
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
                return layer(kept.get(player), world)
                        .filter(found -> !found.useBlocks())
                        .isPresent();
            }

            @Override
            public void refused(PlayerId player) {
                if (told.add(player)) {
                    messenger.send(player, said(player, "hands_off"));
                }
            }
        });
    }

    /** Everyone still here goes back to the normal layer; who left before keeps theirs. */
    @Override
    public void shutdown() {
        goneOffline.close();
        teleports.close();
        kept.known().forEach(player -> kept.put(player, ""));
        kept.save();
        views.together();
    }

    /**
     * The one question of every channel: may {@code actor} see, hear or hit {@code target}? Layers separate only
     * two who stand in the same world, so a realm counts only there, as they stand now. Whoever
     * is not known yet (no world, or their realm not read) is perceived: seen for a moment in the wrong layer is
     * better than invisible for good.
     */
    boolean perceives(Realm.Channel channel, PlayerId actor, String actorWorld, PlayerId target, String targetWorld) {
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

    Optional<String> of(PlayerId player) {
        return Optional.of(kept.get(player)).filter(realm -> !realm.isEmpty());
    }

    /** At the player's own wish: by command or the Places page. */
    Entered ask(PlayerId player, String id) {
        boolean allowed = places.realm(id).map(Realm::playersMayEnter).orElse(true);
        return enter(player, id, allowed || permissions.has(player, ADMIN));
    }

    Entered enter(PlayerId player, String id) {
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
        leave(player);
        keep(player, id);
        messenger.send(player, said(player, "entered").replace("{realm}", name(player, realm)));
        return Entered.OK;
    }

    synchronized boolean leave(PlayerId player) {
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
        String id = kept.get(player);
        boolean out = !id.isEmpty()
                && layer(id, body.head().world())
                        .filter(found -> !body.dead() || found.stayOnDeath())
                        .isEmpty();
        if (out && leave(player)) {
            messenger.send(player, said(player, "left"));
        }
        views.update(player);
    }

    /** A respawn can be quicker than a turn. */
    void revived(PlayerId player) {
        boolean stays = places.realm(kept.get(player)).map(Realm::stayOnDeath).orElse(false);
        if (!stays && leave(player)) {
            messenger.send(player, said(player, "left"));
        }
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

    String said(PlayerId player, String key) {
        return translations.text(player, "multiversaltale.realm." + key);
    }
}
