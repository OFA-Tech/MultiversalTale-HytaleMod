package net.ofatech.hytaletemplate.infrastructure.platforms.placeholderapi;

import at.helpch.placeholderapi.PlaceholderAPI;
import at.helpch.placeholderapi.expansion.PlaceholderExpansion;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.time.Instant;
import java.util.List;
import net.ofatech.hytaletemplate.api.GreetingApi;
import net.ofatech.hytaletemplate.api.TemplateApi;
import net.ofatech.hytaletemplate.domain.model.PlayerId;

/** Outbound: exposes our greetings as {@code %hytaletemplate_greeted%} and {@code %hytaletemplate_last_greeted%}. */
final class GreetingExpansion extends PlaceholderExpansion {

    private final GreetingApi greetings;

    GreetingExpansion(GreetingApi greetings) {
        this.greetings = greetings;
    }

    @Override
    public String getIdentifier() {
        return "hytaletemplate";
    }

    @Override
    public String getAuthor() {
        return "CaioMBA";
    }

    @Override
    public String getVersion() {
        return TemplateApi.VERSION;
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public List<String> getPlaceholders() {
        return List.of("%hytaletemplate_greeted%", "%hytaletemplate_last_greeted%");
    }

    @Override
    public String onPlaceholderRequest(PlayerRef player, String params) {
        if (player == null) {
            return null;
        }
        PlayerId id = PlayerId.of(player.getUuid());
        return switch (params) {
            case "greeted" -> PlaceholderAPI.booleanValue(greetings.hasBeenGreeted(id));
            case "last_greeted" ->
                greetings.lastGreetedAt(id).map(Instant::toString).orElse("");
            default -> null;
        };
    }
}
