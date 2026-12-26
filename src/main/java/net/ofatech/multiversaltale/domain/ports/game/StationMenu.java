package net.ofatech.multiversaltale.domain.ports.game;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.PlayerInfo;
import net.ofatech.multiversaltale.domain.model.station.Station;

/** What the Stations page can do. Every right is checked again on every call; answers are in the player's language. */
public interface StationMenu {

    /** Those the player owns or is a member of; admins get all. */
    List<Station> stations(PlayerId viewer);

    boolean manages(PlayerId viewer, Station station);

    String nameOf(PlayerId player);

    /** About a body covering this station now or within a day. */
    Optional<String> notice(PlayerId viewer, Station station);

    /** Who else is online, by name. */
    List<PlayerInfo> others(PlayerId viewer);

    String price(PlayerId viewer);

    CompletableFuture<String> create(PlayerId player, String name);

    CompletableFuture<String> go(PlayerId player, String station);

    String rename(PlayerId player, String station, String name);

    /** @param other null when nobody was picked */
    String invite(PlayerId player, String station, PlayerId other);

    /** A member takes themselves out with their own id. */
    String remove(PlayerId player, String station, PlayerId member);

    String handOver(PlayerId player, String station, PlayerId member);

    String close(PlayerId player, String station);
}
