package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.domain.model.claim.ChunkSpot;
import net.ofatech.controlcore.domain.model.claim.Claim;
import net.ofatech.controlcore.domain.model.claim.Trust;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.ports.game.StationClaims;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** A server claim of 3 by 3 chunks around the deck. It does not count against any player's claim limit. */
public final class ControlCoreStationClaims implements StationClaims {

    private final ClaimsApi claims;
    private final Log log;
    private final Set<String> told = ConcurrentHashMap.newKeySet();

    public ControlCoreStationClaims(ClaimsApi claims, Log log) {
        this.claims = claims;
        this.log = log;
    }

    static StationClaims connect(Log log) {
        return new ControlCoreStationClaims(ControlCoreApi.get().claims(), log);
    }

    @Override
    public boolean working() {
        return claims.problem().isEmpty();
    }

    @Override
    public Optional<String> create(String name, String world, int blockX, int blockZ) {
        ChunkSpot middle = ChunkSpot.ofBlock(world, blockX, blockZ);
        var created = claims.createServer(name, middle);
        if (!created.isSuccess()) {
            log.warn("No claim for station " + name + ": " + created.error());
            return Optional.empty();
        }
        String id = created.value().id();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) {
                    continue;
                }
                var added = claims.addChunk(id, new ChunkSpot(world, middle.x() + x, middle.z() + z));
                if (!added.isSuccess()) {
                    log.warn("No claim for station " + name + ": " + added.error());
                    release(id);
                    return Optional.empty();
                }
            }
        }
        return Optional.of(id);
    }

    @Override
    public Optional<String> find(String name, String world, int blockX, int blockZ) {
        ChunkSpot middle = ChunkSpot.ofBlock(world, blockX, blockZ);
        return claims.all().stream()
                .filter(claim -> claim.owner().isEmpty()
                        && claim.name().equals(name)
                        && claim.chunks().contains(middle))
                .map(Claim::id)
                .findFirst();
    }

    @Override
    public boolean keep(Station station) {
        Optional<Claim> found = claims.find(station.claim());
        if (found.isEmpty()) {
            return false;
        }
        Claim claim = found.get();
        boolean done = claim.name().equals(station.name())
                || claims.rename(claim.id(), station.name()).isSuccess();
        if (claim.openToUse()) {
            done &= claims.setOpenToUse(claim.id(), false).isSuccess();
        }
        Set<net.ofatech.controlcore.domain.model.PlayerId> wanted = new HashSet<>();
        Trust trust = station.state() == Station.State.CLOSED ? Trust.USE : Trust.BUILD;
        Set<net.ofatech.multiversaltale.domain.model.PlayerId> people = new HashSet<>(station.members());
        people.add(station.owner());
        for (var person : people) {
            var other = new net.ofatech.controlcore.domain.model.PlayerId(person.value());
            wanted.add(other);
            if (claim.trusted().get(other) != trust) {
                var trusted = claims.trust(claim.id(), other, trust);
                done &= trusted.isSuccess();
                // ControlCore's claim-trusted setting counts for server claims too.
                if (!trusted.isSuccess() && told.add(claim.id())) {
                    log.warn("Station " + station.name() + ": ControlCore did not trust a player in its claim,"
                            + " who cannot build there until it does: " + trusted.error());
                }
            }
        }
        for (var other : claim.trusted().keySet()) {
            if (!wanted.contains(other)) {
                done &= claims.untrust(claim.id(), other).isSuccess();
            }
        }
        if (done) {
            told.remove(claim.id());
        }
        return done;
    }

    @Override
    public boolean release(String claimId) {
        return claims.find(claimId).isEmpty() || claims.delete(claimId).isSuccess();
    }
}
