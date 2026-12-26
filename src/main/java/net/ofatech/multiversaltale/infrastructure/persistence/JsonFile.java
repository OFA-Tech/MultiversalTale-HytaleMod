package net.ofatech.multiversaltale.infrastructure.persistence;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * One JSON file written atomically. A file that is not valid JSON is moved aside, and one that cannot be
 * opened is never written over, so a bad read cannot erase what was stored.
 */
final class JsonFile {

    private static final Gson GSON =
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;
    private final Log log;
    private final String contents;
    private volatile boolean readOnly;
    private volatile boolean toldReadOnly;

    JsonFile(Path file, Log log, String contents) {
        this.file = file;
        this.log = log;
        this.contents = contents;
    }

    <T> Optional<T> read(Type type) {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        String text;
        try {
            text = Files.readString(file);
        } catch (CharacterCodingException e) {
            return broken(e);
        } catch (IOException e) {
            readOnly = true;
            log.error(
                    "Could not open " + contents + " in " + file + "; it is left untouched and changes to it are not"
                            + " saved until the server restarts",
                    e);
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(GSON.fromJson(text, type));
        } catch (JsonParseException e) {
            return broken(e);
        }
    }

    /** For content that is valid JSON and still not what belongs here. */
    <T> Optional<T> broken(Exception e) {
        log.error("Could not read " + contents + " from " + file + "; " + moveAside(), e);
        return Optional.empty();
    }

    private String moveAside() {
        String name = file.getFileName() + ".broken-" + System.currentTimeMillis();
        Path broken = file.resolveSibling(name);
        // Two files broken within one millisecond would otherwise ask for the same name.
        for (int n = 2; Files.exists(broken); n++) {
            broken = file.resolveSibling(name + "-" + n);
        }
        try {
            Files.move(file, broken);
            return "moved it to " + broken + " and starting empty";
        } catch (IOException e) {
            readOnly = true;
            return "could not move it aside (" + e.getMessage() + "); starting empty, and changes to it are not saved"
                    + " until the file is fixed and the server restarted";
        }
    }

    /** Keeps the file as it is beside itself, before an upgrade writes over it. */
    void copy(String suffix) {
        Path copy = file.resolveSibling(file.getFileName() + suffix);
        try {
            if (!Files.exists(copy)) {
                Files.copy(file, copy);
            }
        } catch (IOException e) {
            leaveAlone("its copy " + copy + " could not be made (" + e.getMessage() + ")");
        }
    }

    /**
     * The file as it is now, kept beside itself and never over an earlier copy. A file that already has its copy gets
     * no second one.
     */
    static Path keepCopy(Path file, String suffix) throws IOException {
        for (int n = 1; ; n++) {
            Path copy = file.resolveSibling(file.getFileName() + suffix + (n == 1 ? "" : "-" + n));
            if (!Files.exists(copy)) {
                return Files.copy(file, copy);
            }
            if (Files.mismatch(file, copy) < 0) {
                return copy;
            }
        }
    }

    void leaveAlone(String why) {
        readOnly = true;
        log.warn(file + " is left untouched and changes to " + contents + " are not saved: " + why);
    }

    boolean write(Object value, Type type) {
        if (readOnly) {
            if (!toldReadOnly) {
                toldReadOnly = true;
                log.warn(file + " was not saved: it could not be used at start; fix the file and restart");
            }
            return false;
        }
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temporary)) {
                GSON.toJson(value, type, writer);
            }
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            log.error("Could not save " + contents + " to " + file, e);
            return false;
        }
    }
}
