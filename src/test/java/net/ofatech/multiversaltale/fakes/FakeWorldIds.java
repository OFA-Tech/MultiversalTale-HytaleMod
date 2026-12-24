package net.ofatech.multiversaltale.fakes;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.ofatech.multiversaltale.domain.ports.place.WorldIds;

public final class FakeWorldIds implements WorldIds {

    public final Map<String, String> ids = new HashMap<>();
    public final Set<String> deleted = new HashSet<>();

    @Override
    public String id(String world) {
        return ids.getOrDefault(world, "first");
    }

    @Override
    public boolean gone(String world, String id) {
        return deleted.contains(world) || !id(world).equals(id);
    }
}
