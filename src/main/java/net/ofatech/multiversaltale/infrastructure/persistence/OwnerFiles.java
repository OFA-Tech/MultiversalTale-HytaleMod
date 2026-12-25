package net.ofatech.multiversaltale.infrastructure.persistence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.ofatech.multiversaltale.domain.ports.place.WorldOwners;

/** A small file in the world's folder: it moves with the world and goes when the world is deleted. */
public final class OwnerFiles implements WorldOwners {

    private final Function<String, Path> folderOf;
    private final Predicate<String> loaded;
    private volatile Set<String> disputed = Set.of();

    /** @param loaded whether the world is open now, saved to disk or not */
    public OwnerFiles(Function<String, Path> folderOf, Predicate<String> loaded) {
        this.folderOf = folderOf;
        this.loaded = loaded;
    }

    @Override
    public Saved read(String world) {
        Path folder = folderOf.apply(world);
        boolean open = loaded.test(world);
        if (Files.notExists(folder)) {
            return new Saved(Optional.empty(), open);
        }
        try (Stream<Path> files = Files.list(folder)) {
            boolean saved = open
                    || files.anyMatch(file -> !file.getFileName().toString().startsWith(FILE));
            return new Saved(owner(folder.resolve(FILE), world), saved);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the world " + world + ": " + e, e);
        }
    }

    /** A file that was cut short can still have two lines: the place must be the one of this world's name. */
    private static Optional<Owner> owner(Path file, String world) throws IOException {
        if (Files.notExists(file)) {
            return Optional.empty();
        }
        // Not readString: it throws on a file cut inside a letter, which would then count as locked for ever.
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        List<String> lines = text.lines().toList();
        return lines.size() == 2
                        && !text.contains("\uFFFD")
                        && !lines.get(0).isBlank()
                        && lines.get(1).replace(':', '_').equals(world)
                ? Optional.of(new Owner(lines.get(0), lines.get(1)))
                : Optional.empty();
    }

    @Override
    public void claim(String world, Owner owner) {
        String wanted = owner.modId() + "\n" + owner.placeId() + "\n";
        try {
            Path folder = Files.createDirectories(folderOf.apply(world));
            Path file = folder.resolve(FILE);
            if (Files.exists(file)
                    && Arrays.equals(Files.readAllBytes(file), wanted.getBytes(StandardCharsets.UTF_8))) {
                return;
            }
            Path written = Files.writeString(folder.resolve(FILE + ".tmp"), wanted);
            Files.move(written, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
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
        return worldFolder != null && Files.exists(worldFolder.resolve(FILE));
    }

    /** False for a folder with nothing but our file: a world that was never finished. */
    public boolean holdsWorld(String world) {
        return read(world).world();
    }
}
