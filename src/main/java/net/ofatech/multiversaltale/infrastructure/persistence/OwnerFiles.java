package net.ofatech.multiversaltale.infrastructure.persistence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;

/** A small file in the world's folder: it moves with the world and goes when the world is deleted. */
public final class OwnerFiles implements WorldOwners {

    public static final String FILE = "multiversaltale_place.txt";

    private final Function<String, Path> folderOf;
    private volatile Set<String> disputed = Set.of();

    public OwnerFiles(Function<String, Path> folderOf) {
        this.folderOf = folderOf;
    }

    @Override
    public Saved read(String world) {
        Path folder = folderOf.apply(world);
        if (Files.notExists(folder)) {
            return new Saved(Optional.empty(), false);
        }
        try (Stream<Path> files = Files.list(folder)) {
            boolean saved =
                    files.anyMatch(file -> !file.getFileName().toString().equals(FILE));
            return new Saved(owner(folder.resolve(FILE)), saved);
        } catch (IOException e) {
            // Unknown is treated as a world of someone else.
            return new Saved(Optional.empty(), true);
        }
    }

    private static Optional<Owner> owner(Path file) throws IOException {
        if (Files.notExists(file)) {
            return Optional.empty();
        }
        List<String> lines = Files.readString(file).lines().toList();
        return lines.size() == 2 && !lines.get(0).isBlank() && !lines.get(1).isBlank()
                ? Optional.of(new Owner(lines.get(0), lines.get(1)))
                : Optional.empty();
    }

    @Override
    public void claim(String world, Owner owner) {
        try {
            Path folder = Files.createDirectories(folderOf.apply(world));
            Files.writeString(folder.resolve(FILE), owner.modId() + "\n" + owner.placeId() + "\n");
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write whose world " + world + " is: " + e, e);
        }
    }

    @Override
    public void disputed(Set<String> worlds) {
        disputed = Set.copyOf(worlds);
    }

    public boolean isDisputed(String world) {
        return disputed.contains(world);
    }

    public static boolean isIn(Path worldFolder) {
        return Files.exists(worldFolder.resolve(FILE));
    }

    /** False for a folder with nothing but our file: a world that was never finished. */
    public boolean holdsWorld(String world) {
        return read(world).world();
    }
}
