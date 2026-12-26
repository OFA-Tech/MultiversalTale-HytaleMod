package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.api.StationsApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.station.LinkChoice;
import net.ofatech.multiversaltale.domain.model.station.LinkPreview;
import net.ofatech.multiversaltale.domain.model.station.Station;
import net.ofatech.multiversaltale.domain.result.Result;

@AutoService(StationsApi.class)
public final class StationService implements StationsApi {

    private final Stations stations;

    private final StationLinks links;

    public StationService(Stations stations, StationLinks links) {
        this.stations = stations;
        this.links = links;
    }

    @Override
    public Result<List<LinkChoice>> linkChoices(PlayerId actor, String station) {
        return links.choices(actor, station);
    }

    @Override
    public CompletableFuture<Result<LinkPreview>> previewLink(PlayerId actor, String station, String body) {
        return links.preview(actor, station, body);
    }

    @Override
    public Result<Station> follow(PlayerId actor, String station, String body) {
        return links.follow(actor, station, body);
    }

    @Override
    public List<Station> list() {
        return stations.all();
    }

    @Override
    public Optional<Station> at(Spot spot) {
        return stations.at(spot);
    }

    @Override
    public List<Station> of(PlayerId player) {
        return stations.all().stream().filter(station -> station.has(player)).toList();
    }
}
