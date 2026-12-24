package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Comparator;
import java.util.Optional;
import java.util.Set;

/**
 * Something that happens in the sky of a world.
 *
 * @param id like mod:name
 * @param name translation key or plain text
 * @param chance from 0 to 1, for each moment
 * @param places ids of the places that see it; the main world is {@link #MAIN_WORLD}
 * @param minutes game minutes; 0 for as long as the eclipse or the night lasts
 * @param weather a Hytale weather; empty if the sky stays as it is
 * @param rank the higher one is shown if two want the same world
 * @param warn whether players are told one game hour before
 */
public record SkyEvent(
        String id,
        String name,
        SkyMoment when,
        double chance,
        Set<String> places,
        int minutes,
        Optional<String> weather,
        int rank,
        boolean warn) {

    public static final String MAIN_WORLD = "multiversaltale:earth";

    /** The one that is shown comes first. It never depends on which mod was loaded first. */
    public static final Comparator<SkyEvent> WINNER_FIRST =
            Comparator.comparingInt(SkyEvent::rank).reversed().thenComparing(SkyEvent::id);

    /** @throws IllegalArgumentException if a value is wrong */
    public SkyEvent {
        places = Set.copyOf(places);
        Check.id(id, "id");
        Check.that(!name.isBlank(), "name needs a text");
        Check.that(chance >= 0 && chance <= 1, "chance must be from 0 to 1");
        Check.that(!places.isEmpty(), "places is empty");
        for (String place : places) {
            Check.id(place, "places");
            Check.that(
                    when != SkyMoment.FULL_MOON && when != SkyMoment.NEW_MOON || place.equals(MAIN_WORLD),
                    "places names " + place + ", but phases of the moon work only for " + MAIN_WORLD);
        }
        Check.that(minutes >= 0, "minutes must be zero or more");
        Check.that(
                when != SkyMoment.NEVER || minutes > 0,
                "minutes must be above zero for an event that is only started by hand");
        Check.that(weather.isEmpty() || !weather.get().isBlank(), "weather needs a text");
    }

    /**
     * Whether it comes in this night. The same world, event and night always give the same answer.
     *
     * @param seed of the world
     */
    public boolean comes(long seed, long night) {
        long mixed = mix(mix(seed ^ mix(id.hashCode())) + night);
        return (mixed >>> 11) * 0x1.0p-53 < chance;
    }

    /** SplitMix64. Written out because Java does not promise that its own random numbers stay the same. */
    private static long mix(long value) {
        long mixed = value + 0x9E3779B97F4A7C15L;
        mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
        return mixed ^ mixed >>> 31;
    }
}
