package net.ofatech.multiversaltale.fakes;

import net.ofatech.multiversaltale.domain.model.danger.Danger;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.params.converter.ArgumentConverter;

/** Turns {@code PRESSURE} in a table of test values into our danger. */
public final class OurDanger implements ArgumentConverter {

    @Override
    public Object convert(Object source, ParameterContext context) {
        return Danger.OURS.stream()
                .filter(danger -> danger.path().equalsIgnoreCase(source.toString()))
                .findFirst()
                .orElseThrow();
    }
}
