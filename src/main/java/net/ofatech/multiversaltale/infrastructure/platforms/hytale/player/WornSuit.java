package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.ItemArmorSlot;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.danger.Suit;

/** Our suit in a player's chest slot. Its durability is the gas, so Hytale saves it and draws the item's bar. */
record WornSuit(ItemContainer armour, ItemStack stack) {

    private static final String ITEM = "MT_Space_Suit";
    private static final short CHEST = (short) ItemArmorSlot.Chest.getValue();

    static Optional<WornSuit> of(Ref<EntityStore> entity, ComponentAccessor<EntityStore> components) {
        var armour = components.getComponent(entity, InventoryComponent.Armor.getComponentType());
        if (armour == null || armour.getInventory().getCapacity() <= CHEST) {
            return Optional.empty();
        }
        ItemStack stack = armour.getInventory().getItemStack(CHEST);
        return ItemStack.isEmpty(stack) || !ITEM.equals(stack.getItemId())
                ? Optional.empty()
                : Optional.of(new WornSuit(armour.getInventory(), stack));
    }

    Suit suit() {
        return Suit.basic(stack.getDurability());
    }

    void keepGas(double seconds) {
        armour.replaceItemStackInSlot(CHEST, stack, stack.withDurability(seconds));
    }
}
