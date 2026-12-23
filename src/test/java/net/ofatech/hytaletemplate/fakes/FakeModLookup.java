package net.ofatech.hytaletemplate.fakes;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.hytaletemplate.domain.ports.mods.ModLookup;

public final class FakeModLookup implements ModLookup {

    public final Set<String> loaded = ConcurrentHashMap.newKeySet();

    @Override
    public boolean isLoaded(String modId) {
        return loaded.contains(modId);
    }
}
