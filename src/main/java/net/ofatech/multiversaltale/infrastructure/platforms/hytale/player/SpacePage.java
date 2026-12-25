package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import javax.annotation.Nonnull;
import net.ofatech.multiversaltale.domain.ports.game.SpaceScreen;

/** Draws a {@link SpaceScreen}. It has nothing to click. */
final class SpacePage extends CustomUIPage {

    private static final String FILES = "Pages/MultiversalTale/";

    private final SpaceScreen screen;

    SpacePage(PlayerRef player, SpaceScreen screen) {
        super(player, CustomPageLifetime.CanDismiss);
        this.screen = screen;
    }

    @Override
    public void build(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull UICommandBuilder commands,
            @Nonnull UIEventBuilder events,
            @Nonnull Store<EntityStore> store) {
        commands.append(FILES + "Space.ui");
        draw(screen.view(), commands);
        screen.onChange(this::show);
    }

    @Override
    public void onDismiss(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        super.onDismiss(ref, store);
        screen.closed();
    }

    private void show(List<String> lines) {
        UICommandBuilder commands = new UICommandBuilder();
        commands.clear("#Lines");
        draw(lines, commands);
        sendUpdate(commands, false);
    }

    private static void draw(List<String> lines, UICommandBuilder commands) {
        for (int i = 0; i < lines.size(); i++) {
            commands.append("#Lines", FILES + "PlaceFact.ui");
            commands.set("#Lines[" + i + "].Text", lines.get(i));
        }
    }
}
