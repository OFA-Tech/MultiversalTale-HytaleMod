package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.domain.model.claim.ChunkSpot;
import net.ofatech.controlcore.domain.model.claim.Claim;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.ports.game.LaunchBaseClaims;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** A server claim of the chunks under the base, open to use: ControlCore has no "doors only". */
public final class ControlCoreLaunchBaseClaims implements LaunchBaseClaims {

    private final ClaimsApi claims;
    private final Log log;

    public ControlCoreLaunchBaseClaims(ClaimsApi claims, Log log) {
        this.claims = claims;
        this.log = log;
    }

    static LaunchBaseClaims connect(Log log) {
        return new ControlCoreLaunchBaseClaims(ControlCoreApi.get().claims(), log);
    }

    @Override
    public Optional<String> create(String name, String world, Collection<Cell> cells) {
        if (claims.problem().isPresent()) {
            return Optional.empty();
        }
        List<ChunkSpot> chunks = cells.stream()
                .map(cell -> ChunkSpot.ofBlock(world, cell.x(), cell.z()))
                .distinct()
                .toList();
        var created = claims.createServer(name, chunks.getFirst());
        if (!created.isSuccess()) {
            log.warn("No claim for " + name + ": " + created.error());
            return Optional.empty();
        }
        String id = created.value().id();
        boolean done = chunks.stream()
                        .skip(1)
                        .allMatch(chunk -> claims.addChunk(id, chunk).isSuccess())
                && claims.setOpenToUse(id, true).isSuccess();
        if (done) {
            return Optional.of(id);
        }
        log.warn("No claim for " + name + ": part of the land is taken");
        release(id);
        return Optional.empty();
    }

    @Override
    public Optional<String> find(String name, String world) {
        return claims.all().stream()
                .filter(claim -> claim.owner().isEmpty()
                        && claim.name().equals(name)
                        && claim.chunks().stream()
                                .anyMatch(chunk -> chunk.world().equals(world)))
                .map(Claim::id)
                .findFirst();
    }

    @Override
    public boolean release(String claimId) {
        return claims.find(claimId).isEmpty() || claims.delete(claimId).isSuccess();
    }
}
