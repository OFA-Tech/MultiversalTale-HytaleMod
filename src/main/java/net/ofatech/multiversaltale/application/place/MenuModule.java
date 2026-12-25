package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.ghost.GhostModule;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.ports.game.Menu;
import net.ofatech.multiversaltale.domain.ports.game.MenuPage;
import net.ofatech.multiversaltale.domain.ports.game.Players;
import net.ofatech.multiversaltale.domain.ports.game.Translations;

/** The way to everything our commands do, for players who type none. */
@AutoService(FeatureModule.class)
public final class MenuModule implements FeatureModule, Menu {

    private final PlacesModule places;
    private final SpaceModule space;
    private final RescueModule rescue;
    private final Players players;
    private final Translations translations;
    private final GhostModule ghosts;

    private Subscription shown = () -> {};

    public MenuModule(
            PlacesModule places,
            SpaceModule space,
            RescueModule rescue,
            Players players,
            Translations translations,
            GhostModule ghosts) {
        this.places = places;
        this.space = space;
        this.rescue = rescue;
        this.players = players;
        this.translations = translations;
        this.ghosts = ghosts;
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(MenuPage.class).ifPresent(page -> shown = page.show(this));
    }

    @Override
    public void shutdown() {
        shown.close();
    }

    @Override
    public List<PlayerInfo> others(PlayerId player) {
        return players.online().stream()
                .filter(other -> !other.id().equals(player))
                .sorted(Comparator.comparing(PlayerInfo::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    public void openPlaces(PlayerId player) {
        places.openPage(player);
    }

    @Override
    public void openSpace(PlayerId player) {
        space.open(player);
    }

    @Override
    public String help(PlayerId player, PlayerId other, boolean pull) {
        if (other == null || players.find(other).isEmpty()) {
            return text(player, "help.unknown");
        }
        return answer(player, pull ? rescue.pull(player, other) : rescue.shareAir(player, other));
    }

    @Override
    public String stopHelping(PlayerId player) {
        return answer(player, rescue.letGo(player));
    }

    @Override
    public String comeBack(PlayerId player) {
        return translations.text(player, "multiversaltale.ghost." + (ghosts.comeBack(player) ? "back" : "none"));
    }

    private String answer(PlayerId player, RescueModule.Answer answer) {
        return text(player, "help." + answer.name().toLowerCase(Locale.ROOT));
    }

    private String text(PlayerId player, String key) {
        return translations.text(player, "multiversaltale.space." + key);
    }
}
