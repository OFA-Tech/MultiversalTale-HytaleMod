package net.ofatech.multiversaltale.domain.model.place;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Whether a world that Hytale is about to open stays closed. */
public final class WorldGate {

    private WorldGate() {}

    /**
     * @param ourName its name starts as those of our own places
     * @param ownerFile it has our file that says whose it is, damaged or not
     * @param listsUs its settings list this mod as required
     * @param disputed two or more places want its name and nothing says whose it is
     * @param check what else is wrong with a world of ours
     * @return why it stays closed; empty to leave it to Hytale
     */
    public static Optional<String> closed(
            boolean ourName, boolean ownerFile, boolean listsUs, boolean disputed, Supplier<Optional<String>> check) {
        // A dispute over a name only closes a world that is ours to close; the places are off either way.
        if (disputed && (ownerFile || listsUs)) {
            return Optional.of("two or more places want it and nothing says whose it is");
        }
        return ourName || (ownerFile && !disputed) ? check.get() : Optional.empty();
    }

    /**
     * What keeps the ground of a world from being the one its place names.
     *
     * @param biomesOf the biomes a terrain file names; empty when there is no such file
     */
    public static Optional<String> terrainProblem(
            String terrain, Function<String, Optional<List<String>>> biomesOf, Predicate<String> biomeExists) {
        if (terrain.equals(PlaceSheet.NO_TERRAIN)) {
            return Optional.empty();
        }
        Optional<List<String>> biomes = biomesOf.apply(terrain);
        if (biomes.isEmpty()) {
            return Optional.of("there is no terrain file " + terrain);
        }
        return biomes.get().stream()
                .filter(biomeExists.negate())
                .findFirst()
                .map(biome -> "the terrain file " + terrain + " names the biome " + biome + ", which does not exist");
    }

    /** The files a place names that the game does not have, each as a line for admins. */
    public static List<String> missingFiles(
            PlaceSheet place,
            Predicate<String> weatherExists,
            Function<String, Optional<List<String>>> biomesOf,
            Predicate<String> biomeExists) {
        List<String> missing = new ArrayList<>();
        if (!weatherExists.test(place.weather())) {
            missing.add(place.id() + ": there is no weather file " + place.weather()
                    + ", so a new world of it gets the game's own sky");
        }
        terrainProblem(place.terrain(), biomesOf, biomeExists)
                .ifPresent(problem -> missing.add(place.id() + ": " + problem + ", so its world does not open"));
        return missing;
    }
}
