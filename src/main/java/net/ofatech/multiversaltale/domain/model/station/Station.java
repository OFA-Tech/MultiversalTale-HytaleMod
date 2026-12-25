package net.ofatech.multiversaltale.domain.model.station;

import java.util.HashSet;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.PlayerId;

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
 */
public record Station(
        String id, int spot, String name, PlayerId owner, Set<PlayerId> members, State state, String claim) {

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

    public Station named(String newName) {
        return new Station(id, spot, newName, owner, members, state, claim);
    }

    public Station withState(State newState) {
        return new Station(id, spot, name, owner, members, newState, claim);
    }

    public Station claimed(String claimId) {
        return new Station(id, spot, name, owner, members, state, claimId);
    }

    public Station with(PlayerId player) {
        Set<PlayerId> more = new HashSet<>(members);
        more.add(player);
        return new Station(id, spot, name, owner, more, state, claim);
    }

    public Station without(PlayerId player) {
        Set<PlayerId> fewer = new HashSet<>(members);
        fewer.remove(player);
        return new Station(id, spot, name, owner, fewer, state, claim);
    }

    /** The new owner leaves the members, and the old one joins them. */
    public Station handedTo(PlayerId newOwner) {
        Set<PlayerId> others = new HashSet<>(members);
        others.remove(newOwner);
        others.add(owner);
        return new Station(id, spot, name, newOwner, others, state, claim);
    }
}
