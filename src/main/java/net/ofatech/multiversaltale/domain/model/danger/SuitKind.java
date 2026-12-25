package net.ofatech.multiversaltale.domain.model.danger;

import java.util.Map;

/**
 * A suit that protects against the dangers: one item and the armour slot it is worn in.
 *
 * @param item id of the Hytale item. Its {@code MaxDurability} must be at least {@code gas}
 * @param covers share of each danger it stops, from 0 to 1, by the danger's id; air is 0 or 1
 * @param gas seconds of breathing when full, from 0 to 86,400
 * @param thrusters whether our hand control pushes its wearer
 */
public record SuitKind(String item, Slot slot, Map<String, Double> covers, double gas, boolean thrusters) {

    /** Of several worn suits, the one that comes first here counts. */
    public enum Slot {
        CHEST,
        HEAD,
        HANDS,
        LEGS
    }

    public SuitKind {
        covers = covers == null ? Map.of() : Map.copyOf(covers);
    }
}
