package net.ofatech.multiversaltale.application.place;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.ofatech.multiversaltale.domain.model.PlayerId;

/** One first word of a command: the ways to write it, and what it does with the rest. */
public record Verb(List<String> forms, BiFunction<PlayerId, String, String> run) {

    public static Map<String, Verb> table(Verb... verbs) {
        Map<String, Verb> table = new LinkedHashMap<>();
        for (Verb verb : verbs) {
            table.put(verb.forms().getFirst().split(" ")[0], verb);
        }
        return table;
    }

    public static Verb of(BiFunction<PlayerId, String, String> run, String... forms) {
        return new Verb(List.of(forms), run);
    }

    /** For the command's description, which is also the list our docs are checked against. */
    public static String forms(Map<String, Verb> table) {
        return String.join(
                ", ",
                table.values().stream().flatMap(verb -> verb.forms().stream()).toList());
    }
}
