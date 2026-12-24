package net.ofatech.multiversaltale.domain.ports.place;

import java.util.Optional;
import java.util.Set;

/** Keeps in each world which place it was made for, so that no other place takes it over. */
public interface WorldOwners {

    /** @param world whether there is a saved world */
    record Saved(Optional<Owner> owner, boolean world) {}

    record Owner(String modId, String placeId) {}

    /** The file in a world's folder that says whose it is. */
    String FILE = "multiversaltale_place.txt";

    /** Knows of no world. */
    WorldOwners NONE = new WorldOwners() {
        @Override
        public Saved read(String world) {
            return new Saved(Optional.empty(), false);
        }

        @Override
        public void claim(String world, Owner owner) {}

        @Override
        public void disputed(Set<String> worlds) {}
    };

    /** @throws RuntimeException if that cannot be told at the moment */
    Saved read(String world);

    /** Writes the owner, also before the world is made. */
    void claim(String world, Owner owner);

    /** The worlds that two or more places want and nothing says whose they are. */
    void disputed(Set<String> worlds);
}
