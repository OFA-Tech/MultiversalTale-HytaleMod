package net.ofatech.multiversaltale;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class CheckIdsTest {

    private static final Pattern ROW = Pattern.compile("^\\|\\s*([A-Z]+\\d+[a-z]?)\\s*\\|");

    /** A failed check is reported by its id alone. */
    @Test
    void noInGameCheckIdIsUsedTwice() throws IOException {
        List<String> ids = Files.readAllLines(Path.of("docs/in-game-checks.md")).stream()
                .flatMap(line -> ROW.matcher(line).results())
                .map(row -> row.group(1))
                .toList();

        assertThat(ids).hasSizeGreaterThan(150).doesNotHaveDuplicates();
    }
}
