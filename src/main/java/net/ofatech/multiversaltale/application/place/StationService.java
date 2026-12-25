package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.List;
import java.util.Optional;
import net.ofatech.multiversaltale.api.StationsApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.station.Station;

@AutoService(StationsApi.class)
public final class StationService implements StationsApi {

    private final Stations stations;

    public StationService(Stations stations) {
        this.stations = stations;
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
