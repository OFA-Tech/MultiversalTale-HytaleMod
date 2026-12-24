package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.server.core.modules.i18n.I18nModule;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.Translations;

public final class HytaleTranslations implements Translations {

    @Override
    public String text(PlayerId player, String key) {
        PlayerRef ref = Universe.get().getPlayer(player.value());
        String language = ref == null ? I18nModule.DEFAULT_LANGUAGE : ref.getLanguage();
        String text = I18nModule.get().getMessage(language, key);
        return text == null ? key : text;
    }
}
