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
        boolean warn,
        Optional<String> kind) {

    public SkyEvent(
            String id,
            String name,
            SkyMoment when,
            double chance,
            Set<String> places,
            int minutes,
            Optional<String> weather,
            int rank,
            boolean warn) {
        this(id, name, when, chance, places, minutes, weather, rank, warn, Optional.empty());
    }

    /** Seven days of game time. */
    public static final int MAX_MINUTES = 7 * 24 * 60;

    public static final String MAIN_WORLD = "multiversaltale:earth";

    /** The one that is shown comes first. It never depends on which mod was loaded first. */
    public static final Comparator<SkyEvent> WINNER_FIRST =
            Comparator.comparingInt(SkyEvent::rank).reversed().thenComparing(SkyEvent::id);

    /** @throws IllegalArgumentException if a value is wrong */
    public SkyEvent {
        Check.that(kind != null, "kind needs a value, empty for none");
        Check.that(when != null, "when needs a value");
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
        Check.that(minutes >= 0 && minutes <= MAX_MINUTES, "minutes must be from 0 to " + MAX_MINUTES);
        Check.that(
                when != SkyMoment.NEVER || minutes > 0,
                "minutes must be above zero for an event that is only started by hand");
        Check.that(weather.isEmpty() || !weather.get().isBlank(), "weather needs a text");
        // A kind is seen and struck only while its weather shows.
        Check.that(kind.isEmpty() || weather.isPresent(), "an event with a kind needs a weather");
    }

    /**
     * The way for other mods to make an event, because it keeps working when events get new values. Without more calls the event
     * comes every time, is seen in the main world, lasts as long as the eclipse or the night, leaves the weather alone, has rank 0
     * and warns.
     */
    public static Builder builder(String id, String name, SkyMoment when) {
        return new Builder(id, name, when);
    }

    public static final class Builder {

        private final String id;
        private final String name;
        private final SkyMoment when;
        private double chance = 1;
        private Set<String> places = Set.of(MAIN_WORLD);
        private int minutes;
        private Optional<String> weather = Optional.empty();
        private int rank;
        private boolean warn = true;
        private Optional<String> kind = Optional.empty();

        private Builder(String id, String name, SkyMoment when) {
            this.id = id;
            this.name = name;
            this.when = when;
        }

        public Builder chance(double value) {
            chance = value;
            return this;
        }

        public Builder places(String... value) {
            places = Set.of(value);
            return this;
        }

        public Builder minutes(int value) {
            minutes = value;
            return this;
        }

        public Builder weather(String value) {
            weather = Optional.of(value);
            return this;
        }

        public Builder rank(int value) {
            rank = value;
            return this;
        }

        public Builder warn(boolean value) {
            warn = value;
            return this;
        }

        /** What it does while shown, for example a storm. */
        public Builder kind(String value) {
            kind = Optional.of(value);
            return this;
        }

        public SkyEvent build() {
            return new SkyEvent(id, name, when, chance, places, minutes, weather, rank, warn, kind);
        }
    }

    /**
     * Whether it comes in this night. The same world, event and night always give the same answer.
     *
     * @param seed of the world
     */
    public boolean comes(long seed, long night) {
        return drawn(seed ^ mix(id.hashCode()), night) < chance;
    }

    /** Where in a day, from 0 to 1, an event of {@link SkyMoment#ANY_TIME} starts. */
    public double timeOfDay(long seed, long day) {
        // Not the draw of comes(): a rare event would then always be early in its day.
        return drawn(seed ^ mix(~id.hashCode()), day);
    }

    private static double drawn(long key, long number) {
        return (mix(mix(key) + number) >>> 11) * 0x1.0p-53;
    }

    /** SplitMix64. Written out because Java does not promise that its own random numbers stay the same. */
    private static long mix(long value) {
        long mixed = value + 0x9E3779B97F4A7C15L;
        mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
        return mixed ^ mixed >>> 31;
    }
}
