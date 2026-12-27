package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.ServerStarted;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.base.BaseResult;
import net.ofatech.multiversaltale.domain.model.base.LaunchBase;
import net.ofatech.multiversaltale.domain.model.place.Air;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseSite;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.Movers;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.place.LaunchBaseStore;

/** Launch bases for the command, the Places page and other mods: the same checks and the same words. */
@AutoService(FeatureModule.class)
public final class LaunchBaseModule implements FeatureModule, LaunchBases.Around {

    static final String PERMISSION = "ofatech.multiversaltale.launchbase";

    private final LaunchBases bases;
    private final Places places;
    private final PlacesModule page;
    private final LaunchBaseSite site;
    private final Movers movers;
    private final Permissions permissions;
    private final Translations translations;
    private final Messenger messenger;
    /** The base each admin was last asked about. */
    private final Map<PlayerId, String> asked = new ConcurrentHashMap<>();

    private Subscription booted;

    public LaunchBaseModule(
            LaunchBaseSite site,
            LaunchBaseStore store,
            Places places,
            PlacesModule page,
            Movers movers,
            Permissions permissions,
            Translations translations,
            Messenger messenger) {
        this.bases = new LaunchBases(site, store, this);
        this.site = site;
        this.places = places;
        this.page = page;
        this.movers = movers;
        this.permissions = permissions;
        this.translations = translations;
        this.messenger = messenger;
    }

    @Override
    public void setup(ModuleContext context) {
        page.launchBases(this);
        booted = context.events().subscribe(ServerStarted.class, event -> bases.recover());
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(LaunchBaseClaims.class).ifPresent(bases::claims);
    }

    @Override
    public void shutdown() {
        booted.close();
        asked.clear();
    }

    @Override
    public boolean allowed(PlayerId player) {
        return permissions.has(player, PERMISSION);
    }

    @Override
    public Optional<Spot> feet(PlayerId player) {
        return movers.feet(player);
    }

    @Override
    public boolean place(String world) {
        return places.in(world).isPresent() || site.mainWorld(world);
    }

    @Override
    public boolean needsAir(String world) {
        return places.in(world)
                .filter(sheet -> Air.of(sheet.pressure(), sheet.air()) == Air.NOT_BREATHABLE)
                .isPresent();
    }

    List<LaunchBase> list() {
        return bases.all();
    }

    CompletableFuture<BaseResult> place(PlayerId admin) {
        asked.remove(admin);
        return told(admin, bases.place(admin));
    }

    CompletableFuture<BaseResult> remove(PlayerId admin, boolean confirmed) {
        return told(admin, bases.remove(admin, confirmed));
    }

    /** The page's yes: it removes only the base that was asked about, and asks again for another one. */
    CompletableFuture<BaseResult> confirm(PlayerId admin) {
        return told(admin, bases.removeAsked(admin, asked.get(admin)));
    }

    /** Whether this admin was asked about the base beside them. */
    boolean asked(PlayerId admin) {
        String about = asked.get(admin);
        return about != null
                && bases.beside(admin).map(LaunchBase::id).filter(about::equals).isPresent();
    }

    String working(PlayerId admin) {
        return translations.text(admin, "multiversaltale.base.working");
    }

    private CompletableFuture<BaseResult> told(PlayerId admin, CompletableFuture<BaseResult> work) {
        return work.thenApply(result -> {
            if (result.end() == BaseResult.End.ASK) {
                asked.put(admin, result.what());
            } else {
                asked.remove(admin);
            }
            String key = "multiversaltale.base." + result.end().name().toLowerCase(java.util.Locale.ROOT);
            messenger.send(admin, translations.text(admin, key).replace("{what}", result.what()));
            return result;
        });
    }
}
