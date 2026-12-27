package net.ofatech.multiversaltale.application.room;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomStatus;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.ports.game.PlayerData;
import net.ofatech.multiversaltale.domain.ports.place.OwnWorlds;
import net.ofatech.multiversaltale.domain.ports.place.WorldIds;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

/** Who owns which Air Maker, and what each player may do with one. */
public final class AirMakers {

    static final String ADMIN = "ofatech.multiversaltale.admin";

    /** The most Air Makers one player may have. */
    public static final int MOST_EACH = 10;

    private static final String PLACED = "air_makers";

    private static final Error TOO_MANY =
            Error.conflict("Room.TooMany", "A player can have " + MOST_EACH + " Air Makers");
    private static final Error NO_MACHINE = Error.notFound("Room.NoMachine", "There is no Air Maker here");
    private static final Error NOT_YOURS =
            Error.forbidden("Room.NotYours", "Only the owner and admins switch an Air Maker");
    private static final Error GIVES_AIR =
            Error.forbidden("Room.GivesAir", "Only the owner and admins break an Air Maker that may give someone air");

    private final Rooms rooms;
    private final Permissions permissions;
    private final PlayerData data;
    private final Places places;
    private final OwnWorlds ownWorlds;
    private final WorldIds worldIds;
    private final Log log;

    /** The loaded machines. One that nobody placed has no owner. */
    private final Map<Place, Optional<PlayerId>> owners = new ConcurrentHashMap<>();

    public AirMakers(
            Rooms rooms,
            Permissions permissions,
            PlayerData data,
            Places places,
            OwnWorlds ownWorlds,
            WorldIds worldIds,
            Log log) {
        this.rooms = rooms;
        this.permissions = permissions;
        this.data = data;
        this.places = places;
        this.ownWorlds = ownWorlds;
        this.worldIds = worldIds;
        this.log = log;
    }

    public Result<Void> mayPlace(PlayerId player) {
        return placedBy(player).stream().filter(this::counts).count() < MOST_EACH
                ? Result.success()
                : Result.failure(TOO_MANY);
    }

    public void placed(String world, Cell machine, Optional<PlayerId> owner, boolean runByMod) {
        load(world, machine, owner, SavedRoom.NEW, runByMod);
    }

    /** Also counts it for its owner again, in case that was lost. */
    public void load(String world, Cell machine, Optional<PlayerId> owner, SavedRoom saved, boolean runByMod) {
        Place place = new Place(world, machine);
        owners.put(place, owner);
        owner.ifPresent(player -> count(player, place, true));
        rooms.load(world, machine, saved, runByMod);
    }

    public void unload(String world, Cell machine) {
        owners.remove(new Place(world, machine));
        rooms.unload(world, machine);
    }

    public void broken(String world, Cell machine) {
        Place place = new Place(world, machine);
        Optional<PlayerId> owner = owners.remove(place);
        if (owner != null) {
            owner.ifPresent(player -> count(player, place, false));
        }
        rooms.broken(world, machine);
    }

    public void closed(String world) {
        owners.keySet().removeIf(place -> place.world().equals(world));
        rooms.closed(world);
    }

    /** Whether this player may switch it, and break it at any time. */
    public boolean mayUse(PlayerId player, String world, Cell machine) {
        Optional<PlayerId> owner = owners.get(new Place(world, machine));
        return owner != null && (owner.equals(Optional.of(player)) || permissions.has(player, ADMIN));
    }

    /** @param player empty for an explosion and anything else that is no player */
    public Result<Void> mayBreak(String world, Cell machine, Optional<PlayerId> player) {
        if (!owners.containsKey(new Place(world, machine))) {
            return Result.success();
        }
        boolean allowed = player.isPresent()
                && (mayUse(player.get(), world, machine)
                        || rooms.status(world, machine)
                                .filter(AirMakers::givesNobodyAir)
                                .isPresent());
        return allowed ? Result.success() : Result.failure(GIVES_AIR);
    }

    public Result<Void> switchTo(PlayerId player, String world, Cell machine, boolean on) {
        if (!owners.containsKey(new Place(world, machine))) {
            return Result.failure(NO_MACHINE);
        }
        if (!mayUse(player, world, machine)) {
            return Result.failure(NOT_YOURS);
        }
        rooms.switchTo(world, machine, on);
        return Result.success();
    }

    private static boolean givesNobodyAir(RoomStatus status) {
        return switch (status.state()) {
            case OPEN, TOO_BIG, NOT_NEEDED -> true;
            case SWITCHED_OFF -> status.secondsLeft() == 0;
            case SEARCHING, FULL, FILLING, LEAKING, NOT_LOADED -> false;
        };
    }

    private synchronized void count(PlayerId player, Place place, boolean add) {
        Set<String> placed = placedBy(player);
        Cell cell = place.cell();
        String saved =
                "%d %d %d %s %s".formatted(cell.x(), cell.y(), cell.z(), worldIds.id(place.world()), place.world());
        if (add ? placed.add(saved) : placed.remove(saved)) {
            data.put(player, PLACED, String.join("\n", placed));
        }
    }

    /** Machines nobody can reach any more do not count. They stay saved, because the sheet of a place can come back. */
    private boolean counts(String saved) {
        String[] parts = saved.split(" ", 5);
        if (parts.length < 5) {
            log.warn("Skipped a damaged line in a player's list of Air Makers: " + saved);
            return false;
        }
        String world = parts[4];
        boolean noSheet = ownWorlds.made(world) && places.in(world).isEmpty();
        return !noSheet && !worldIds.gone(world, parts[3]);
    }

    private Set<String> placedBy(PlayerId player) {
        return data.get(player, PLACED)
                .filter(saved -> !saved.isEmpty())
                .map(saved -> new LinkedHashSet<>(List.of(saved.split("\n"))))
                .orElseGet(LinkedHashSet::new);
    }

    private record Place(String world, Cell cell) {}
}
