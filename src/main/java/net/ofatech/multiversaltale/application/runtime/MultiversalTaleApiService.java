package net.ofatech.multiversaltale.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.multiversaltale.api.DangersApi;
import net.ofatech.multiversaltale.api.GhostsApi;
import net.ofatech.multiversaltale.api.LaunchBasesApi;
import net.ofatech.multiversaltale.api.MultiversalTaleApi;
import net.ofatech.multiversaltale.api.MultiversalTaleEvents;
import net.ofatech.multiversaltale.api.PlacesApi;
import net.ofatech.multiversaltale.api.RealmsApi;
import net.ofatech.multiversaltale.api.RoomsApi;
import net.ofatech.multiversaltale.api.SkyApi;
import net.ofatech.multiversaltale.api.SpaceApi;
import net.ofatech.multiversaltale.api.StationsApi;
import net.ofatech.multiversaltale.api.SuitsApi;
import net.ofatech.multiversaltale.api.WorldsApi;
import net.ofatech.multiversaltale.api.ZonesApi;

@AutoService(MultiversalTaleApi.class)
public final class MultiversalTaleApiService implements MultiversalTaleApi {

    private final MultiversalTaleEvents events;
    private final RoomsApi rooms;
    private final SkyApi sky;
    private final DangersApi dangers;
    private final SuitsApi suits;
    private final PlacesApi places;
    private final WorldsApi worlds;
    private final ZonesApi zones;
    private final SpaceApi space;
    private final StationsApi stations;
    private final GhostsApi ghosts;
    private final LaunchBasesApi launchBases;
    private final RealmsApi realms;

    public MultiversalTaleApiService(
            MultiversalTaleEvents events,
            RoomsApi rooms,
            SkyApi sky,
            DangersApi dangers,
            SuitsApi suits,
            PlacesApi places,
            WorldsApi worlds,
            ZonesApi zones,
            SpaceApi space,
            StationsApi stations,
            GhostsApi ghosts,
            LaunchBasesApi launchBases,
            RealmsApi realms) {
        this.realms = realms;
        this.ghosts = ghosts;
        this.launchBases = launchBases;
        this.events = events;
        this.rooms = rooms;
        this.sky = sky;
        this.dangers = dangers;
        this.suits = suits;
        this.places = places;
        this.worlds = worlds;
        this.zones = zones;
        this.space = space;
        this.stations = stations;
    }

    @Override
    public MultiversalTaleEvents events() {
        return events;
    }

    @Override
    public RoomsApi rooms() {
        return rooms;
    }

    @Override
    public SkyApi sky() {
        return sky;
    }

    @Override
    public PlacesApi places() {
        return places;
    }

    @Override
    public SuitsApi suits() {
        return suits;
    }

    @Override
    public DangersApi dangers() {
        return dangers;
    }

    @Override
    public ZonesApi zones() {
        return zones;
    }

    @Override
    public WorldsApi worlds() {
        return worlds;
    }

    @Override
    public SpaceApi space() {
        return space;
    }

    @Override
    public StationsApi stations() {
        return stations;
    }

    @Override
    public LaunchBasesApi launchBases() {
        return launchBases;
    }

    @Override
    public GhostsApi ghosts() {
        return ghosts;
    }

    @Override
    public RealmsApi realms() {
        return realms;
    }
}
