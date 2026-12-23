package net.ofatech.hytaletemplate.domain.ports.mods;

public interface ModLookup {

    /** Whether the mod {@code "Group:Name"} is installed and not failed or disabled. */
    boolean isLoaded(String modId);
}
