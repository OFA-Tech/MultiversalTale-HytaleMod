package net.ofatech.multiversaltale.domain.model.sky;

import java.util.Optional;

/**
 * The weather of a whole world.
 *
 * @param weather the weather the world is made to show; empty when Hytale picks it for each player, so it cannot be told
 * @param event id of the sky event we show it for; empty when it is not ours
 */
public record WeatherNow(Optional<String> weather, Optional<String> event) {

    public boolean forced() {
        return weather.isPresent();
    }
}
