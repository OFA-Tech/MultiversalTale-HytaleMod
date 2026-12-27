package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import java.util.Set;

/** Hytale 0.8.3's real water fluid ids, still and flowing, read from Assets.zip Server/Item/Block/Fluids/. */
public final class HytaleFluids {

    private static final Set<String> WATER =
            Set.of("Water_Source", "Water", "Water_Finite", "Water_NoRegen", "Water_Source_NoRegen");

    private HytaleFluids() {}

    /** True only for one of Hytale's five real water ids; never a substring match. */
    public static boolean isWater(String fluidId) {
        return fluidId != null && WATER.contains(fluidId);
    }
}
