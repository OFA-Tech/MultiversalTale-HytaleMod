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
import net.ofatech.multiversaltale.domain.model.danger.SuitKind;
import net.ofatech.multiversaltale.domain.model.danger.SuitKinds;

/** The suit in a player's armour. Its durability is the gas, so Hytale saves it and draws the item's bar. */
record WornSuit(ItemContainer armour, short slot, ItemStack stack, SuitKind kind) {

    static Optional<WornSuit> of(Ref<EntityStore> entity, ComponentAccessor<EntityStore> components, SuitKinds kinds) {
        var armour = components.getComponent(entity, InventoryComponent.Armor.getComponentType());
        if (armour == null) {
            return Optional.empty();
        }
        ItemContainer worn = armour.getInventory();
        for (SuitKind.Slot wanted : SuitKind.Slot.values()) {
            short slot = (short) hytale(wanted).getValue();
            if (worn.getCapacity() <= slot) {
                continue;
            }
            ItemStack stack = worn.getItemStack(slot);
            if (ItemStack.isEmpty(stack)) {
                continue;
            }
            var kind = kinds.of(stack.getItemId()).filter(found -> found.slot() == wanted);
            if (kind.isPresent()) {
                return Optional.of(new WornSuit(worn, slot, stack, kind.get()));
            }
        }
        return Optional.empty();
    }

    private static ItemArmorSlot hytale(SuitKind.Slot slot) {
        return switch (slot) {
            case CHEST -> ItemArmorSlot.Chest;
            case HEAD -> ItemArmorSlot.Head;
            case HANDS -> ItemArmorSlot.Hands;
            case LEGS -> ItemArmorSlot.Legs;
        };
    }

    Suit suit() {
        double capacity = Math.min(kind.gas(), stack.getMaxDurability());
        return new Suit(kind.covers(), Math.min(stack.getDurability(), capacity), capacity, kind.thrusters());
    }

    void keepGas(double seconds) {
        armour.replaceItemStackInSlot(slot, stack, stack.withDurability(seconds));
    }
}
