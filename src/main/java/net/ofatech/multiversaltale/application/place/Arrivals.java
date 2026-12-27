package net.ofatech.multiversaltale.application.place;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

/** Who has just come into a world, so that rooms there can be searched before anything harms them. */
public final class Arrivals {

    private static final Duration JUST = Duration.ofSeconds(10);

    private final Clock clock;
    private final Duration just;
    private final Map<PlayerId, Stay> stays = new ConcurrentHashMap<>();
    private final Map<PlayerId, Bed> beds = new ConcurrentHashMap<>();

    public Arrivals(Clock clock) {
        this(clock, JUST);
    }

    Arrivals(Clock clock, Duration just) {
        this.clock = clock;
        this.just = just;
    }

    /** Has to be asked again and again: whoever was not asked about for a while has been away. */
    public boolean justArrived(PlayerId player, String world) {
        Instant now = clock.now();
        Stay stay = stays.compute(player, (id, before) -> {
            boolean same = before != null
                    && before.world().equals(world)
                    && !now.isAfter(before.seen().plus(just));
            return new Stay(world, same ? before.since() : now, now);
        });
        return now.isBefore(stay.since().plus(just));
    }

    public void left(PlayerId player) {
        stays.remove(player);
        endBedWait(player);
    }

    void wokeAtBed(PlayerId player, Spot landing) {
        beds.put(player, new Bed(landing, clock.now()));
    }

    Optional<Bed> bed(PlayerId player) {
        return Optional.ofNullable(beds.get(player));
    }

    void endBedWait(PlayerId player) {
        beds.remove(player);
    }

    boolean waitingAtBed(PlayerId player, String world) {
        return bed(player)
                .filter(bed -> bed.in(world) && bed.mayDoubt(clock.now()))
                .isPresent();
    }

    record Bed(Spot landing, Instant since) {
        boolean in(String world) {
            return landing.world().equals(world);
        }

        boolean mayDoubt(Instant now) {
            return now.isBefore(since.plusSeconds(30));
        }

        boolean mayLoad(Instant now) {
            return now.isBefore(since.plusSeconds(10));
        }
    }

    private record Stay(String world, Instant since, Instant seen) {}
}
