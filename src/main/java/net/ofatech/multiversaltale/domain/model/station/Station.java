package net.ofatech.multiversaltale.domain.model.station;

import java.util.HashSet;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * A player's space station: a record and a piece of land in open space.
 *
 * @param id never changes
 * @param spot its number in {@link StationGrid}, never used by another station
 * @param name chosen by the owner
 * @param owner who it belongs to
 * @param members who else may go there and build; after closing, who may still use what is there
 * @param state being made, open or closed
 * @param claim the id of its server claim; empty while there is none
 * @param link the body it goes with in open space; empty for one that stays still
 * @param still where a station that stays still is in the solar system, in blocks
 * @param microPlanet whether the station is a micro-planet: its name stays the station's name, and undoing it
 *                    returns it to "none" at its current spot
 * @param lane the lane it orbits in while it is a micro-planet, empty when it is not one; only says which lane it is
 * @param laneKm how far from the Sun it orbits, saved when it was made, whatever the sheets say later
 * @param shrinkSeconds real seconds the station's air has been known and under half the micro-planet threshold
 */
public record Station(
        String id,
        int spot,
        String name,
        PlayerId owner,
        Set<PlayerId> members,
        State state,
        String claim,
        String link,
        Optional<Vec> still,
        boolean microPlanet,
        Optional<String> lane,
        OptionalDouble laneKm,
        long shrinkSeconds) {

    /** A station with no saved lane distance. */
    public Station(
            String id,
            int spot,
            String name,
            PlayerId owner,
            Set<PlayerId> members,
            State state,
            String claim,
            String link,
            Optional<Vec> still,
            boolean microPlanet,
            Optional<String> lane) {
        this(id, spot, name, owner, members, state, claim, link, still, microPlanet, lane, OptionalDouble.empty(), 0L);
    }

    /** A station that goes with a body. */
    public Station(
            String id,
            int spot,
            String name,
            PlayerId owner,
            Set<PlayerId> members,
            State state,
            String claim,
            String link) {
        this(id, spot, name, owner, members, state, claim, link, Optional.empty(), false, Optional.empty());
    }

    public static final int MOST_MEMBERS = 8;

    /** The longest name, the same as a ControlCore claim allows. */
    public static final int MAX_NAME = 32;

    public enum State {
        MAKING,
        OPEN,
        CLOSED
    }

    public Station {
        members = Set.copyOf(members);
    }

    public boolean has(PlayerId player) {
        return owner.equals(player) || members.contains(player);
    }

    /** @param where its spot when it follows nothing, else empty */
    public Station following(String body, Optional<Vec> where) {
        return new Station(
                id, spot, name, owner, members, state, claim, body, where, microPlanet, lane, laneKm, shrinkSeconds);
    }

    public Station withMicroPlanet(boolean microPlanet) {
        return new Station(
                id, spot, name, owner, members, state, claim, link, still, microPlanet, lane, laneKm, shrinkSeconds);
    }

    public Station withLane(String lane, OptionalDouble laneKm) {
        return new Station(
                id,
                spot,
                name,
                owner,
                members,
                state,
                claim,
                link,
                still,
                microPlanet,
                Optional.ofNullable(lane),
                laneKm,
                shrinkSeconds);
    }

    public Station named(String newName) {
        return new Station(
                id, spot, newName, owner, members, state, claim, link, still, microPlanet, lane, laneKm, shrinkSeconds);
    }

    public Station withState(State newState) {
        return new Station(
                id, spot, name, owner, members, newState, claim, link, still, microPlanet, lane, laneKm, shrinkSeconds);
    }

    public Station claimed(String claimId) {
        return new Station(
                id, spot, name, owner, members, state, claimId, link, still, microPlanet, lane, laneKm, shrinkSeconds);
    }

    public Station with(PlayerId player) {
        Set<PlayerId> more = new HashSet<>(members);
        more.add(player);
        return new Station(
                id, spot, name, owner, more, state, claim, link, still, microPlanet, lane, laneKm, shrinkSeconds);
    }

    public Station without(PlayerId player) {
        Set<PlayerId> fewer = new HashSet<>(members);
        fewer.remove(player);
        return new Station(
                id, spot, name, owner, fewer, state, claim, link, still, microPlanet, lane, laneKm, shrinkSeconds);
    }

    /** The new owner leaves the members, and the old one joins them. */
    public Station handedTo(PlayerId newOwner) {
        Set<PlayerId> others = new HashSet<>(members);
        others.remove(newOwner);
        others.add(owner);
        return new Station(
                id, spot, name, newOwner, others, state, claim, link, still, microPlanet, lane, laneKm, shrinkSeconds);
    }

    public Station withShrinkSeconds(long shrinkSeconds) {
        return new Station(
                id, spot, name, owner, members, state, claim, link, still, microPlanet, lane, laneKm, shrinkSeconds);
    }
}
