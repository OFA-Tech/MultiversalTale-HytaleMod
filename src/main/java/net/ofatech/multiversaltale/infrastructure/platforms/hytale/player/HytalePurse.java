package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.CombinedItemContainer;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiPredicate;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.Purse;

/** Pays from the hotbar, the storage and the backpack. */
public final class HytalePurse implements Purse {

    @Override
    public CompletableFuture<Boolean> has(PlayerId player, int ironBars, int copperBars) {
        return inTheirWorld(player, HytalePurse::holds, price(ironBars, copperBars));
    }

    @Override
    public CompletableFuture<Boolean> take(PlayerId player, int ironBars, int copperBars) {
        return inTheirWorld(player, HytalePurse::pay, price(ironBars, copperBars));
    }

    static boolean holds(ItemContainer bags, List<ItemStack> price) {
        return price.isEmpty() || bags.canRemoveItemStacks(price);
    }

    /** All of the price or none of it. */
    static boolean pay(ItemContainer bags, List<ItemStack> price) {
        return price.isEmpty() || bags.removeItemStacks(price, true, true).succeeded();
    }

    private static CompletableFuture<Boolean> inTheirWorld(
            PlayerId player, BiPredicate<ItemContainer, List<ItemStack>> work, List<ItemStack> price) {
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
        return bars(ironBars, copperBars).entrySet().stream()
                .map(bar -> new ItemStack(bar.getKey(), bar.getValue()))
                .toList();
    }

    /** The bars to ask for, by item id; a metal that costs nothing is left out. */
    static Map<String, Integer> bars(int ironBars, int copperBars) {
        Map<String, Integer> bars = new LinkedHashMap<>();
        if (ironBars > 0) {
            bars.put("Ingredient_Bar_Iron", ironBars);
        }
        if (copperBars > 0) {
            bars.put("Ingredient_Bar_Copper", copperBars);
        }
        return bars;
    }
}
