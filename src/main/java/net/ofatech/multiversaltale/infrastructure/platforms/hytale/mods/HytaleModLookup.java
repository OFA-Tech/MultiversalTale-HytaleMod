package net.ofatech.multiversaltale.infrastructure.platforms.hytale.mods;

import com.hypixel.hytale.common.plugin.PluginIdentifier;
import com.hypixel.hytale.server.core.plugin.PluginBase;
import com.hypixel.hytale.server.core.plugin.PluginClassLoader;
import com.hypixel.hytale.server.core.plugin.PluginManager;
import com.hypixel.hytale.server.core.plugin.PluginState;
import net.ofatech.multiversaltale.domain.ports.mods.ModLookup;

public final class HytaleModLookup implements ModLookup {

    @Override
    public boolean isLoaded(String modId) {
        PluginIdentifier id;
        try {
            id = PluginIdentifier.fromString(modId);
        } catch (RuntimeException e) {
            return false;
        }
        PluginBase plugin = PluginManager.get().getPlugin(id);
        return plugin != null && !plugin.getState().isInactive();
    }

    @Override
    public boolean isInstalled(String modId) {
        return isLoaded(modId)
                || PluginManager.get().getAvailablePlugins().keySet().stream()
                        .anyMatch(id -> id.toString().equals(modId));
    }

    @Override
    public boolean runs(Object code) {
        ClassLoader loader = code.getClass().getClassLoader();
        if (!(loader instanceof PluginClassLoader own) || own.isInServerClassPath()) {
            return true;
        }
        return PluginManager.get().getPlugins().stream()
                .anyMatch(plugin -> plugin.getClass().getClassLoader() == loader
                        && !plugin.getState().isInactive()
                        && plugin.getState() != PluginState.SHUTDOWN);
    }
}
