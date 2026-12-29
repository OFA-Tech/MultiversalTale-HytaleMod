package net.ofatech.multiversaltale.domain.model.space;

import net.ofatech.sciencecore.domain.science.Calculations;
import net.ofatech.sciencecore.domain.science.Light;

/** A model takes no free colour, only one of Hytale's gradients; a star takes the nearest to its own. */
public final class StarColours {

    private StarColours() {}

    /** What each gradient of Colored_Cotton makes of the light grey (236) of our star texture, read from Hytale 0.8.3. */
    private enum Gradient {
        Orange(243, 192, 98),
        Yellow(239, 208, 122),
        Cream(254, 249, 216),
        White(255, 255, 255),
        Grey(226, 221, 249),
        Blue(103, 214, 251);

        private final int red;
        private final int green;
        private final int blue;

        Gradient(int red, int green, int blue) {
            this.red = red;
            this.green = green;
            this.blue = blue;
        }

        /** How far from a colour whose largest part is 255, at the same brightness. */
        private double from(Light.Rgb colour) {
            double full = 255.0 / Math.max(red, Math.max(green, blue));
            return Math.pow(red * full - colour.red(), 2)
                    + Math.pow(green * full - colour.green(), 2)
                    + Math.pow(blue * full - colour.blue(), 2);
        }
    }

    /** @param kelvin of the surface; below 1,000 K a star hardly glows and takes the colour of 1,000 K */
    public static String gradient(double kelvin) {
        Light.Rgb colour = Calculations.get().light().starColour(Math.max(kelvin, 1000));
        Gradient nearest = Gradient.Orange;
        for (Gradient gradient : Gradient.values()) {
            if (gradient.from(colour) < nearest.from(colour)) {
                nearest = gradient;
            }
        }
        return nearest.name();
    }
}
