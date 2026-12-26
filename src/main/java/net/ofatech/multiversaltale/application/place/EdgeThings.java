package net.ofatech.multiversaltale.application.place;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.game.LooseThings;

/** At the edge of an area: items cross like a player, shots end, creatures turn back. */
final class EdgeThings implements LooseThings.Turn {

    // shortcut: every thing is looked at every tick, only the moving is limited; look at a part of them each tick if
    // a server with very many shows it in its tick times.
    static final int MOVES_PER_TICK = 32;

    private final SpaceAreas areas;

    /** An item waiting to cross with the speed it had, or the last spot where a creature was inside. */
    private record Memo(Spot at, Vec speed) {}

    /** Per world, only of what was there last tick, so it holds nothing that is gone. */
    private final Map<String, Map<UUID, Memo>> memos = new ConcurrentHashMap<>();

    /** Real seconds after a closed station opens again that its loose items still last. */
    static final double AFTER_REOPENING = 120;

    private final Function<Spot, OptionalDouble> closedFor;

    /** @param closedFor real seconds until the station around a spot opens again */
    EdgeThings(SpaceAreas areas, Function<Spot, OptionalDouble> closedFor) {
        this.areas = areas;
        this.closedFor = closedFor;
    }

    @Override
    public Consumer<LooseThings.Thing> tick(String world) {
        Map<UUID, Memo> next = new HashMap<>();
        Map<UUID, Memo> last = Optional.ofNullable(memos.put(world, next)).orElse(Map.of());
        int[] moves = {MOVES_PER_TICK};
        return thing -> take(thing, last.get(thing.id()), next, moves);
    }

    private void take(LooseThings.Thing thing, Memo memo, Map<UUID, Memo> next, int[] moves) {
        Spot at = thing.at();
        if (thing.kind() == LooseThings.Thing.Kind.ITEM) {
            closedFor.apply(at).ifPresent(seconds -> thing.lastAtLeast(seconds + AFTER_REOPENING));
        }
        // A spot that is in no area any more is left alone: there is no "same place" to take it to.
        Optional<SpaceAreas.Step> step = areas.crossing(at).filter(found -> !found.stand());
        if (step.isEmpty()) {
            if (thing.kind() == LooseThings.Thing.Kind.CREATURE) {
                next.put(thing.id(), new Memo(at, Vec.ZERO));
            } else if (memo != null) {
                // The edge moved away from a waiting item: it goes on as before.
                thing.move(at, 0, memo.speed());
            }
            return;
        }
        switch (thing.kind()) {
            case SHOT -> thing.remove();
            case CREATURE -> {
                // One the edge has passed over, or that was never seen inside, is left where it is.
                if (memo == null || areas.crossing(memo.at()).isPresent()) {
                    return;
                }
                next.put(thing.id(), memo);
                if (moves[0] > 0) {
                    moves[0]--;
                    thing.move(memo.at(), 0, Vec.ZERO);
                } else {
                    thing.hold(at);
                }
            }
            case ITEM -> {
                Memo waiting = memo != null ? memo : new Memo(at, thing.speed());
                SpaceAreas.Step to = step.get();
                if (moves[0] > 0 && thing.loaded(to.to())) {
                    moves[0]--;
                    thing.move(to.to(), to.turn(), new OpenSpace.Frame(Vec.ZERO, to.turn()).logical(waiting.speed()));
                } else {
                    next.put(thing.id(), waiting);
                    thing.hold(waiting.at());
                }
            }
        }
    }
}
