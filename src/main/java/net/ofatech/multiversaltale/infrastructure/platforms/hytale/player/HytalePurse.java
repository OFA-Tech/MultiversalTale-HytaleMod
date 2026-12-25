package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.CombinedItemContainer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiPredicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.Purse;

/** Pays from the hotbar, the storage and the backpack. */
public final class HytalePurse implements Purse {

    @Override
    public CompletableFuture<Boolean> has(PlayerId player, int ironBars, int copperBars) {
        return inTheirWorld(
                player,
                (bags, price) -> price.isEmpty() || bags.canRemoveItemStacks(price),
                price(ironBars, copperBars));
    }

    @Override
    public CompletableFuture<Boolean> take(PlayerId player, int ironBars, int copperBars) {
        return inTheirWorld(
                player,
                (bags, price) -> price.isEmpty()
                        || bags.removeItemStacks(price, true, true).succeeded(),
                price(ironBars, copperBars));
    }

    private static CompletableFuture<Boolean> inTheirWorld(
            PlayerId player, BiPredicate<CombinedItemContainer, List<ItemStack>> work, List<ItemStack> price) {
        PlayerRef found = Universe.get().getPlayer(player.value());
        var entity = found == null ? null : found.getReference();
        if (entity == null) {
            return CompletableFuture.completedFuture(false);
        }
        CompletableFuture<Boolean> done = new CompletableFuture<>();
        entity.getStore().getExternalData().getWorld().execute(() -> {
            try {
                CombinedItemContainer bags = bags(player);
                done.complete(bags != null && work.test(bags, price));
            } catch (RuntimeException e) {
                done.completeExceptionally(e);
            }
        });
        return done;
    }

    /** Null while the player is not in a world. */
    private static CombinedItemContainer bags(PlayerId player) {
        PlayerRef found = Universe.get().getPlayer(player.value());
        var entity = found == null ? null : found.getReference();
        return entity == null || !entity.isValid()
                ? null
                : InventoryComponent.getCombined(entity.getStore(), entity, InventoryComponent.HOTBAR_STORAGE_BACKPACK);
    }

    private static List<ItemStack> price(int ironBars, int copperBars) {
        List<ItemStack> price = new ArrayList<>();
        if (ironBars > 0) {
            price.add(new ItemStack("Ingredient_Bar_Iron", ironBars));
        }
        if (copperBars > 0) {
            price.add(new ItemStack("Ingredient_Bar_Copper", copperBars));
        }
        return price;
    }
}
