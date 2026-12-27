package net.ofatech.multiversaltale.domain.ports.mods;

public interface ModLookup {

    /** Whether the mod {@code "Group:Name"} is installed and not failed or disabled. */
    boolean isLoaded(String modId);

    /** Whether the runtime discovered the mod, including one it did not enable. */
    default boolean isInstalled(String modId) {
        return isLoaded(modId);
    }

    /** Whether the mod this object's code came from is still loaded. */
    default boolean runs(Object code) {
        return true;
    }
}
