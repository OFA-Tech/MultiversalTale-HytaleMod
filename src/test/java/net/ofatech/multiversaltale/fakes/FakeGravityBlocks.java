package net.ofatech.multiversaltale.fakes;

import java.util.HashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.GravityBlocks;

/** Saved block data survives unload; power and the rooms that were searched do not. */
public final class FakeGravityBlocks implements GravityBlocks {
    private final Map<Spot, Boolean> saved = new HashMap<>();
    public Rules rules;

    @Override
    public void connect(Rules rules) {
        this.rules = rules;
    }

    public void place(Spot at) {
        if (!rules.mayPlace(at)) {
            throw new IllegalArgumentException("Outside the station footprint");
        }
        saved.put(at, false);
        load(at);
    }

    public void load(Spot at) {
        rules.load(at, saved.get(at));
    }

    public void breakBlock(Spot at) {
        saved.remove(at);
        rules.unload(at);
    }

    @Override
    public boolean save(Spot at, boolean on) {
        return saved.replace(at, on) != null;
    }
}
