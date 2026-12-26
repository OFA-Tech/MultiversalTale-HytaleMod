package net.ofatech.multiversaltale.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.ofatech.multiversaltale.infrastructure.persistence.PlaceFiles;
import org.junit.jupiter.api.Test;

class SheetKeysTest {

    /** Reading a sheet keeps only the last of two entries with one name, without a word. */
    @Test
    void noShippedSheetNamesAKeyTwiceInOneObject() {
        List<String> twice = new ArrayList<>();
        PlaceFiles.shipped().forEach((file, text) -> {
            try {
                walk(new JsonReader(new StringReader(text)), file, twice);
            } catch (IOException e) {
                throw new AssertionError(file, e);
            }
        });

        assertThat(twice).isEmpty();
    }

    private static void walk(JsonReader json, String at, List<String> twice) throws IOException {
        JsonToken next = json.peek();
        if (next == JsonToken.BEGIN_OBJECT) {
            json.beginObject();
            Set<String> names = new HashSet<>();
            while (json.hasNext()) {
                String name = json.nextName();
                if (!names.add(name)) {
                    twice.add(at + " " + name);
                }
                walk(json, at + " " + name, twice);
            }
            json.endObject();
        } else if (next == JsonToken.BEGIN_ARRAY) {
            json.beginArray();
            while (json.hasNext()) {
                walk(json, at, twice);
            }
            json.endArray();
        } else {
            json.skipValue();
        }
    }
}
