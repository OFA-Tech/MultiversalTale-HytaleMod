package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.EmergencyCalled;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.EmergencyCall;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.CallDisplay;
import net.ofatech.multiversaltale.domain.ports.game.CallMarkers;
import net.ofatech.multiversaltale.domain.ports.game.Groups;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.PlayerData;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

/** Players who float in space call for help, and those who pass out call their group by themselves. */
@AutoService(FeatureModule.class)
public final class CallModule implements FeatureModule {

    private static final Duration LASTS = Duration.ofMinutes(10);
    private static final String LAST_CHOICE = "call.to";
    private static final String AUTOMATIC = "call.auto";
    private static final String OFF = "off";

    private final Bodies bodies;
    private final Places places;
    private final DriftModule drifting;
    private final DangerModule dangers;
    private final PlayerData data;
    private final Clock clock;
    private final CallMarkers markers;

    /** Everyone online, as of their last turn. */
    private final Map<PlayerId, Seen> seen = new ConcurrentHashMap<>();

    private final Map<PlayerId, Open> open = new ConcurrentHashMap<>();

    /** Kept while a player is offline, so rejoining does not skip the wait. */
    private final Map<PlayerId, Instant> lastCalls = new ConcurrentHashMap<>();

    /** Who has helped each player since their trouble began, so no mod pays twice for one. */
    private final Map<PlayerId, Set<PlayerId>> helpers = new ConcurrentHashMap<>();

    /** Players whose passing out was already handled. */
    private final Set<PlayerId> passedOut = ConcurrentHashMap.newKeySet();

    private volatile PlaceSettings settings;
    private volatile CallDisplay display;
    private volatile Groups groups = player -> Set.of();
    private Subscription leaving = () -> {};
    private final EventPublisher events;

    public CallModule(
            Bodies bodies,
            Places places,
            DriftModule drifting,
            DangerModule dangers,
            PlayerData data,
            Clock clock,
            CallMarkers markers,
            EventPublisher events) {
        this.events = events;
        this.bodies = bodies;
        this.places = places;
        this.drifting = drifting;
        this.dangers = dangers;
        this.data = data;
        this.clock = clock;
        this.markers = markers;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(this::turn);
        markers.show(this::openCallsFor);
        leaving = context.events().subscribe(PlayerLeft.class, event -> {
            seen.remove(event.player().id());
            open.remove(event.player().id());
        });
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(CallDisplay.class).ifPresent(found -> display = found);
        context.capabilities().find(Groups.class).ifPresent(found -> groups = found);
        context.capabilities().find(PlaceSettings.class).ifPresent(found -> settings = found);
    }

    @Override
    public void shutdown() {
        leaving.close();
        settings = null;
    }

    enum To {
        GROUP,
        NEAR
    }

    enum Answer {
        SENT,
        NOBODY,
        TOO_SOON,
        NOT_FLOATING
    }

    /** @param chosen who gets it; empty for the same as last time, which is the group at first */
    Answer call(PlayerId caller, Optional<To> chosen) {
        chosen.ifPresent(to -> data.put(caller, LAST_CHOICE, to.name()));
        To to = chosen.or(() -> data.get(caller, LAST_CHOICE).map(To::valueOf)).orElse(To.GROUP);
        PlaceSettings now = settings;
        if (now == null || !seen.containsKey(caller) || drifting.drift(caller).isEmpty()) {
            return Answer.NOT_FLOATING;
        }
        Instant last = lastCalls.get(caller);
        if (last != null && last.plusSeconds(now.callWait()).isAfter(clock.now())) {
            return Answer.TOO_SOON;
        }
        if (!send(caller, to == To.GROUP ? group(caller) : near(caller, now.callReach()))) {
            return Answer.NOBODY;
        }
        lastCalls.put(caller, clock.now());
        return Answer.SENT;
    }

    /** The gas in the worn suit at the player's last turn; empty without a suit. */
    OptionalInt gasPercent(PlayerId player) {
        Seen last = seen.get(player);
        return last == null ? OptionalInt.empty() : last.gasPercent();
    }

    boolean calling(PlayerId player) {
        return open.containsKey(player);
    }

    /** Their call ends, as they were brought along. */
    void rescued(PlayerId player) {
        open.remove(player);
    }

    /** Whether this player is calling or passed out, and this is the first this helper does for them since. */
    boolean firstHelp(PlayerId player, PlayerId helper) {
        return (calling(player) || dangers.passedOut(player))
                && helpers.computeIfAbsent(player, id -> ConcurrentHashMap.newKeySet())
                        .add(helper);
    }

    /** Neither calling nor passed out: whatever comes next is new trouble. */
    private void forgetHelpOnceOver(PlayerId player) {
        if (!calling(player) && !dangers.passedOut(player)) {
            helpers.remove(player);
        }
    }

    /** Whether passing out calls the player's group. It does until the player switches it off. */
    void automatic(PlayerId player, boolean on) {
        if (on) {
            data.remove(player, AUTOMATIC);
        } else {
            data.put(player, AUTOMATIC, OFF);
        }
    }

    boolean isAutomatic(PlayerId player) {
        return data.get(player, AUTOMATIC).isEmpty();
    }

    /** Whether the player is in a group with anyone else, online or not. */
    boolean hasGroup(PlayerId player) {
        return groups.membersWith(player).stream().anyMatch(member -> !member.equals(player));
    }

    private void turn(LivingBody body) {
        PlayerId player = body.player();
        OptionalInt gas =
                body.suit().map(suit -> OptionalInt.of(suit.percent())).orElse(OptionalInt.empty());
        seen.put(player, new Seen(body.head(), gas));
        boolean lost = !body.dead() && drifting.drift(player).isPresent();
        open.computeIfPresent(
                player, (id, call) -> lost && call.since().plus(LASTS).isAfter(clock.now()) ? call : null);
        forgetHelpOnceOver(player);
        if (!lost || !dangers.passedOut(player)) {
            passedOut.remove(player);
        } else if (passedOut.add(player) && isAutomatic(player)) {
            // Only ever the group: a helpless player's position is not for strangers.
            if (send(player, group(player))) {
                display.calledForYou(player);
            }
        }
    }

    private boolean send(PlayerId caller, Set<PlayerId> to) {
        CallDisplay shown = display;
        Optional<EmergencyCall> call = describe(caller);
        if (shown == null || to.isEmpty() || call.isEmpty()) {
            return false;
        }
        forgetHelpOnceOver(caller);
        open.put(caller, new Open(clock.now(), to));
        to.forEach(player -> shown.received(player, call.get()));
        events.announce(new EmergencyCalled(caller));
        return true;
    }

    private Set<PlayerId> group(PlayerId caller) {
        return groups.membersWith(caller).stream()
                .filter(player -> !player.equals(caller) && seen.containsKey(player))
                .collect(Collectors.toUnmodifiableSet());
    }

    private Set<PlayerId> near(PlayerId caller, int reach) {
        Spot from = seen.get(caller).head();
        return seen.entrySet().stream()
                .filter(other -> !other.getKey().equals(caller))
                .filter(other -> other.getValue().head().world().equals(from.world()))
                .filter(other -> vec(other.getValue().head()).minus(vec(from)).length() <= reach)
                .map(Map.Entry::getKey)
                .collect(Collectors.toUnmodifiableSet());
    }

    private List<EmergencyCall> openCallsFor(PlayerId viewer) {
        return open.entrySet().stream()
                .filter(call -> call.getValue().to().contains(viewer))
                .flatMap(call -> describe(call.getKey()).stream())
                .toList();
    }

    private Optional<EmergencyCall> describe(PlayerId caller) {
        double speed =
                drifting.drift(caller).map(drift -> drift.speed().length()).orElse(0.0);
        return Optional.ofNullable(seen.get(caller))
                .flatMap(now -> places.in(now.head().world())
                        .map(place -> new EmergencyCall(caller, place, now.head(), now.gasPercent(), speed)));
    }

    private static Vec vec(Spot spot) {
        return new Vec(spot.x(), spot.y(), spot.z());
    }

    private record Seen(Spot head, OptionalInt gasPercent) {}

    private record Open(Instant since, Set<PlayerId> to) {}
}
