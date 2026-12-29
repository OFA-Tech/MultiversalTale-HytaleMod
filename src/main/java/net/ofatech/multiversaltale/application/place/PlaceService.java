package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.ofatech.multiversaltale.api.PlacesApi;
import net.ofatech.multiversaltale.application.sky.SkyEntries;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.ModIds;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.TripEnd;
import net.ofatech.multiversaltale.domain.ports.game.Permissions;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

@AutoService(PlacesApi.class)
public final class PlaceService implements PlacesApi {

    private final Places places;
    private final PlaceWorlds worlds;
    private final SkyEntries sky;
    private final Permissions permissions;
    private final PlacesModule travel;

    public PlaceService(
            Places places, PlaceWorlds worlds, SkyEntries sky, Permissions permissions, PlacesModule travel) {
        this.places = places;
        this.worlds = worlds;
        this.sky = sky;
        this.permissions = permissions;
        this.travel = travel;
    }

    @Override
    public Subscription register(String modId, int priority, String sheet) {
        ModIds.refuseOurs(modId);
        return places.register(modId, priority, sheet);
    }

    @Override
    public List<PlaceSheet> list() {
        return places.all().stream()
                .sorted(Comparator.comparing(PlaceSheet::id))
                .toList();
    }

    @Override
    public Optional<PlaceSheet> get(String id) {
        return places.get(id);
    }

    @Override
    public Optional<String> universeOf(String placeId) {
        return places.universeOf(placeId);
    }

    @Override
    public Optional<String> counterpart(String placeId, String universeId) {
        return places.counterpart(placeId, universeId);
    }

    @Override
    public Optional<String> sourceOf(String placeId) {
        return places.sourceOf(placeId);
    }

    @Override
    public Optional<String> whyUnavailable(String id) {
        return places.get(id).flatMap(worlds::whyUnavailable);
    }

    @Override
    public List<PlaceCatalog.Problem> problems() {
        return places.problems();
    }

    @Override
    public CompletableFuture<TripEnd> travel(PlayerId player, String placeId) {
        return travel.travelFor(player, placeId);
    }

    @Override
    public CompletableFuture<TripEnd> goBack(PlayerId player) {
        return travel.goBackFor(player);
    }

    @Override
    public Result<Void> reload(PlayerId player) {
        if (!permissions.has(player, PlacesModule.RELOAD)) {
            return Result.failure(NOT_ALLOWED);
        }
        places.reload();
        sky.reload();
        return Result.success();
    }

    private static final Error NOT_ALLOWED = Error.forbidden("Places.NotAllowed", "This player may not reload places");
}
