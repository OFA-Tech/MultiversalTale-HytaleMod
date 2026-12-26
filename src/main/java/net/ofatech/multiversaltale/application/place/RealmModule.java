package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    /** Off until everything a realm promises is separated: no server lets anyone in before that. */
    volatile boolean open;

    private Subscription goneOffline = () -> {};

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
            Scheduler scheduler) {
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
    }

    @Override
    public void setup(ModuleContext context) {
        page.realms(this);
        bodies.everySecond(this::turn);
        bodies.onRevived(this::revived);
        goneOffline = context.events()
                .subscribe(PlayerLeft.class, event -> kept.leave(event.player().id()));
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(PlayerKeep.class).ifPresent(kept::store);
    }

    /** Everyone still here goes back to the normal layer; who left before keeps theirs. */
    @Override
    public void shutdown() {
        goneOffline.close();
        kept.known().forEach(player -> kept.put(player, ""));
        kept.save();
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
        if (!open) {
            return Entered.NOT_OPEN;
        }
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
        if (id.isEmpty()) {
            return;
        }
        Realm realm = places.realm(id)
                .filter(found -> worldOf(found).map(body.head().world()::equals).orElse(false))
                .filter(found -> !body.dead() || found.stayOnDeath())
                .orElse(null);
        if (realm == null && leave(player)) {
            messenger.send(player, said(player, "left"));
        }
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
