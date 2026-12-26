package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.controlcore.domain.model.claim.ChunkSpot;
import net.ofatech.controlcore.domain.model.claim.Claim;
import net.ofatech.controlcore.domain.model.claim.Trust;
import net.ofatech.controlcore.domain.result.Error;
import net.ofatech.controlcore.domain.result.Result;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreStationClaimsTest {

    private final Map<String, Claim> land = new LinkedHashMap<>();
    private final List<String> refuses = new ArrayList<>();
    private final RecordingLog log = new RecordingLog();
    private final ControlCoreStationClaims claims = new ControlCoreStationClaims(api(), log);
    private final PlayerId ana = PlayerId.of(UUID.randomUUID());
    private final PlayerId bo = PlayerId.of(UUID.randomUUID());

    @Test
    void aServerClaimOfThreeByThreeChunksIsMadeAroundTheDeck() {
        String id = claims.create("Home", "space", 1024, 0).orElseThrow();

        Claim claim = land.get(id);
        assertThat(claim.owner()).isEmpty();
        assertThat(claim.name()).isEqualTo("Home");
        List<ChunkSpot> expected = new ArrayList<>();
        for (int x = 31; x <= 33; x++) {
            for (int z = -1; z <= 1; z++) {
                expected.add(new ChunkSpot("space", x, z));
            }
        }
        assertThat(claim.chunks()).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void aClaimThatCannotBeFinishedIsGivenUp() {
        refuses.add("addChunk");

        assertThat(claims.create("Home", "space", 1024, 0)).isEmpty();
        assertThat(land).isEmpty();
    }

    @Test
    void onlyOurOwnClaimIsFoundAgain() {
        String id = claims.create("Home", "space", 1024, 0).orElseThrow();

        assertThat(claims.find("Home", "space", 1024, 0)).contains(id);
        assertThat(claims.find("Other", "space", 1024, 0)).isEmpty();
        assertThat(claims.find("Home", "space", 1280, 0)).isEmpty();

        land.put(id, land.get(id).trusting(other(bo), Optional.of(Trust.BUILD)));
        land.put("players", Claim.of("players", "Mine", Optional.of(other(bo)), chunk(64), Instant.EPOCH));
        assertThat(claims.find("Mine", "space", 2048, 0)).isEmpty();
    }

    @Test
    void theClaimFollowsItsStationAndOnlyUsingIsLeftOnceItIsClosed() {
        String id = claims.create("Home", "space", 1024, 0).orElseThrow();
        Station station = new Station("s", 0, "Home", ana, Set.of(bo), Station.State.OPEN, id, "multiversaltale:moon");

        assertThat(claims.keep(station)).isTrue();
        assertThat(land.get(id).trusted()).isEqualTo(Map.of(other(ana), Trust.BUILD, other(bo), Trust.BUILD));

        land.put(id, land.get(id).open(true));
        assertThat(claims.keep(station.named("New").without(bo))).isTrue();
        assertThat(land.get(id).name()).isEqualTo("New");
        assertThat(land.get(id).openToUse()).isFalse();
        assertThat(land.get(id).trusted()).isEqualTo(Map.of(other(ana), Trust.BUILD));

        assertThat(claims.keep(station.withState(Station.State.CLOSED))).isTrue();
        assertThat(land.get(id).trusted()).isEqualTo(Map.of(other(ana), Trust.USE, other(bo), Trust.USE));
    }

    @Test
    void aClaimThatIsGoneOrRefusesAChangeIsSaid() {
        String id = claims.create("Home", "space", 1024, 0).orElseThrow();
        Station station = new Station("s", 0, "Home", ana, Set.of(), Station.State.OPEN, id, "multiversaltale:moon");
        refuses.add("trust");

        assertThat(claims.keep(station)).isFalse();
        land.clear();
        assertThat(claims.keep(station)).isFalse();
    }

    @Test
    void aPlayerControlCoreWillNotTrustIsToldToTheAdminOncePerClaim() {
        String id = claims.create("Home", "space", 1024, 0).orElseThrow();
        Station station = new Station("s", 0, "Home", ana, Set.of(bo), Station.State.OPEN, id, "multiversaltale:moon");
        refuses.add("trust");

        claims.keep(station);
        claims.keep(station);

        assertThat(log.lines)
                .filteredOn(line -> line.contains("Station Home: ControlCore did not trust"))
                .hasSize(1);
        // Once it works and fails again, it is news again.
        refuses.clear();
        assertThat(claims.keep(station)).isTrue();
        refuses.add("trust");
        claims.keep(station.withState(Station.State.CLOSED));
        assertThat(log.lines)
                .filteredOn(line -> line.contains("Station Home: ControlCore did not trust"))
                .hasSize(2);
    }

    /** A claim is of whole columns: its spots have no height, so it reaches from bedrock to sky. */
    @Test
    void aClaimedChunkHasNoHeight() {
        assertThat(ChunkSpot.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .containsExactly("world", "x", "z");
    }

    @Test
    void releasingIsDoneOnceTheLandIsFree() {
        String id = claims.create("Home", "space", 1024, 0).orElseThrow();
        refuses.add("delete");
        assertThat(claims.release(id)).isFalse();
        refuses.clear();
        assertThat(claims.release(id)).isTrue();
        assertThat(land).isEmpty();
        assertThat(claims.release(id)).isTrue();
    }

    private static net.ofatech.controlcore.domain.model.PlayerId other(PlayerId player) {
        return new net.ofatech.controlcore.domain.model.PlayerId(player.value());
    }

    private static ChunkSpot chunk(int x) {
        return new ChunkSpot("space", x, 0);
    }

    /** ControlCore's claims as far as stations use them; a method named in refuses fails. */
    private ClaimsApi api() {
        return (ClaimsApi) Proxy.newProxyInstance(
                ClaimsApi.class.getClassLoader(), new Class<?>[] {ClaimsApi.class}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (refuses.contains(name)) {
                        return Result.failure(Error.conflict("Claims.No", "No"));
                    }
                    return switch (name) {
                        case "problem" -> Optional.empty();
                        case "all" -> List.copyOf(land.values());
                        case "find" -> Optional.ofNullable(land.get((String) args[0]));
                        case "createServer" ->
                            save(Claim.of(
                                    UUID.randomUUID().toString(),
                                    (String) args[0],
                                    Optional.empty(),
                                    (ChunkSpot) args[1],
                                    Instant.EPOCH));
                        case "addChunk" -> save(land.get((String) args[0]).with((ChunkSpot) args[1]));
                        case "rename" -> save(land.get((String) args[0]).named((String) args[1]));
                        case "setOpenToUse" -> save(land.get((String) args[0]).open((boolean) args[1]));
                        case "trust" ->
                            save(land.get((String) args[0])
                                    .trusting(
                                            (net.ofatech.controlcore.domain.model.PlayerId) args[1],
                                            Optional.of((Trust) args[2])));
                        case "untrust" ->
                            save(land.get((String) args[0])
                                    .trusting(
                                            (net.ofatech.controlcore.domain.model.PlayerId) args[1], Optional.empty()));
                        case "delete" -> {
                            land.remove((String) args[0]);
                            yield Result.success();
                        }
                        default -> throw new UnsupportedOperationException(name);
                    };
                });
    }

    private Result<Claim> save(Claim claim) {
        land.put(claim.id(), claim);
        return Result.success(claim);
    }
}
