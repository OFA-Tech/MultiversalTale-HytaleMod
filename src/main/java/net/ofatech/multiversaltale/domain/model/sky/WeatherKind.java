package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Spot;

/**
 * A kind of weather another mod adds. A place's sheet asks for it by its id, like for ours.
 *
 * @param id the adding mod's id, a colon and a name, in small letters
 * @param title translation key or plain text
 * @param needsAir whether it only comes where our storms can
 * @param hurts whether its strikes can hurt players
 * @param breaksBlocks whether its strikes can break blocks
 * @param weather a Hytale weather shown while it lasts; without one, the sheet's or the place's own
 * @param strike what it does
 */
public record WeatherKind(
        String id,
        String title,
        boolean needsAir,
        boolean hurts,
        boolean breaksBlocks,
        Optional<String> weather,
        Strike strike) {

    /** Called on the world's own thread. What it really does cannot be checked. */
    @FunctionalInterface
    public interface Strike {
        void strike(String world, Spot spot);
    }

    /** @throws IllegalArgumentException if a value is wrong */
    public WeatherKind {
        Check.id(id, "id");
        Check.that(title != null && !title.isBlank(), "title needs a text");
        Check.that(weather != null && (weather.isEmpty() || !weather.get().isBlank()), "weather needs a text");
        Check.that(strike != null, "strike needs a value");
    }

    public static Builder builder(String id, String title, Strike strike) {
        return new Builder(id, title, strike);
    }

    public static final class Builder {

        private final String id;
        private final String title;
        private final Strike strike;
        private boolean needsAir;
        private boolean hurts;
        private boolean breaksBlocks;
        private Optional<String> weather = Optional.empty();

        private Builder(String id, String title, Strike strike) {
            this.id = id;
            this.title = title;
            this.strike = strike;
        }

        public Builder needsAir() {
            needsAir = true;
            return this;
        }

        public Builder hurtsPlayers() {
            hurts = true;
            return this;
        }

        public Builder breaksBlocks() {
            breaksBlocks = true;
            return this;
        }

        public Builder weather(String value) {
            Check.that(value != null, "weather needs a text, not null");
            weather = Optional.of(value);
            return this;
        }

        public WeatherKind build() {
            return new WeatherKind(id, title, needsAir, hurts, breaksBlocks, weather, strike);
        }
    }
}
