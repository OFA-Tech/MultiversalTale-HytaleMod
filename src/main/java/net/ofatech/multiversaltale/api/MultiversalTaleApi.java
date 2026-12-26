package net.ofatech.multiversaltale.api;

import java.util.Optional;

/**
 * Entry point for other mods. Available once this mod finished {@code setup()}; declare this mod
 * in your manifest {@code Dependencies} (or {@code OptionalDependencies}) so it loads first.
 *
 * <pre>{@code
 * MultiversalTaleApi.find().ifPresent(api -> api.events().subscribe(PlayerJoined.class, e -> { }));
 * }</pre>
 */
public interface MultiversalTaleApi {

    /** Version of this API contract (semantic versioning). */
    String VERSION = "1.0.0";

    /**
     * @return the running API
     * @throws IllegalStateException if the mod is not loaded or not set up yet
     */
    static MultiversalTaleApi get() {
        return MultiversalTaleApiProvider.get();
    }

    /** @return the running API, or empty if the mod is not loaded or not set up yet */
    static Optional<MultiversalTaleApi> find() {
        return MultiversalTaleApiProvider.find();
    }

    default String apiVersion() {
        return VERSION;
    }

    MultiversalTaleEvents events();

    RoomsApi rooms();

    SkyApi sky();

    DangersApi dangers();

    SuitsApi suits();

    ZonesApi zones();

    PlacesApi places();

    WorldsApi worlds();

    SpaceApi space();

    StationsApi stations();

    LaunchBasesApi launchBases();

    GhostsApi ghosts();

    RealmsApi realms();
}
