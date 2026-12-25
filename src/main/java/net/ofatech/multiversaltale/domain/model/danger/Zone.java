package net.ofatech.multiversaltale.domain.model.danger;

import java.util.Optional;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.place.Vec;

/**
 * How strong one danger is in one part of a place. It has a box or biomes.
 *
 * @param until name of what, once reached, ends the zone for a player
 * @param hint shown on entering: a translation key or a plain text
 */
public record Zone(
        String id,
        String place,
        Optional<Box> box,
        Set<String> biomes,
        String danger,
        double strength,
        Optional<String> until,
        Optional<String> hint) {

    public Zone {
        need(id.matches("[a-z0-9_]+:[a-z0-9_]+"), "id must look like mod:name");
        need(!place.isBlank(), "place needs a text");
        need(box.isPresent() != !biomes.isEmpty(), "area needs either biomes or the corners from and to");
        need(!danger.isBlank(), "danger needs a text");
        need(!danger.equals(Danger.AIR.id()), Danger.AIR.id() + " cannot be a zone's danger yet");
        need(strength > 0 && strength <= 1, "strength must be above 0 and at most 1");
        need(until.map(name -> !name.isBlank()).orElse(true), "until needs a text");
        biomes = Set.copyOf(biomes);
    }

    private static void need(boolean right, String message) {
        if (!right) {
            throw new IllegalArgumentException(message);
        }
    }

    /** Two corners in block coordinates, both inside, in any order. */
    public record Box(Vec from, Vec to) {

        public boolean contains(double x, double y, double z) {
            return within(x, from.x(), to.x()) && within(y, from.y(), to.y()) && within(z, from.z(), to.z());
        }

        private static boolean within(double at, double one, double two) {
            return at >= Math.min(one, two) && at < Math.max(one, two) + 1;
        }
    }
}
