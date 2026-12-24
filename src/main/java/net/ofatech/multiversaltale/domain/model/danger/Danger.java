package net.ofatech.multiversaltale.domain.model.danger;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Something that can harm a player. Times and harm are for a human without a suit; all are game rules. Two dangers with
 * the same id are the same danger.
 *
 * @param id like {@code mymod:toxin}
 * @param title translation key or plain text
 * @param secondsToFull how long the meter takes to fill
 * @param firstSign how full the meter is at the first warning, from 0 to 1
 * @param harmPerSecond share of full health, once the meter is full
 * @param effect what a full meter does besides harm
 * @param opposite id of a danger it pushes down first, as cold and heat do
 * @param needsGas whether a suit stops it only while it has gas
 * @param stoppedByRooms whether a full room keeps it out
 */
public record Danger(
        String id,
        String title,
        double secondsToFull,
        double firstSign,
        double harmPerSecond,
        Optional<Affliction> effect,
        Optional<String> opposite,
        boolean needsGas,
        boolean stoppedByRooms,
        Texts texts) {

    /** The mod part of the ids of our own dangers. */
    private static final String OURS_PREFIX = "multiversaltale:";

    /**
     * Translation keys or plain texts.
     *
     * @param soon without it there is no warning between the first sign and the harm
     * @param death needed for a danger that takes health
     */
    public record Texts(String firstSign, Optional<String> soon, String harm, Optional<String> death) {

        /** @throws IllegalArgumentException if a text is blank */
        public Texts {
            check(!firstSign.isBlank(), "firstSign needs a text");
            check(soon.filter(String::isBlank).isEmpty(), "soon needs a text");
            check(!harm.isBlank(), "harm needs a text");
            check(death.filter(String::isBlank).isEmpty(), "death needs a text");
        }
    }

    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_.-]+");

    /** @throws IllegalArgumentException if a value is wrong; the message starts with its field */
    public Danger {
        check(ID.matcher(id).matches(), "id must be like mod:name, in lower case, not " + id);
        check(!title.isBlank(), "title needs a text");
        // Hytale has one breath bar, so only our air goes without a meter.
        check(
                secondsToFull >= 1 && secondsToFull <= 86_400 || secondsToFull == 0 && id.equals(OURS_PREFIX + "air"),
                "secondsToFull must be from 1 to 86400");
        check(firstSign >= 0 && firstSign <= 1, "firstSign must be from 0 to 1");
        check(harmPerSecond >= 0 && harmPerSecond <= 1000, "harmPerSecond must be from 0 to 1000");
        check(harmPerSecond == 0 || texts.death().isPresent(), "death needs a text for a danger that takes health");
    }

    public static final Danger PRESSURE = ours("pressure", 10, 0, 0.05, Affliction.PASSED_OUT, null, true, false, true);

    /** Has no meter of ours: Hytale's own breath bar is used. */
    public static final Danger AIR = ours("air", 0, 0, 0, null, null, true, false, false);

    public static final Danger COLD = ours("cold", 60, 5 / 60.0, 0.02, Affliction.SLOWED, "heat", false, true, true);
    public static final Danger HEAT = ours("heat", 60, 5 / 60.0, 0.02, null, "cold", false, true, true);

    /** Takes no health: it stops natural healing. */
    public static final Danger RADIATION =
            ours("radiation", 600, 0.1, 0, Affliction.NOT_HEALING, null, false, true, false);

    public static final List<Danger> OURS = List.of(PRESSURE, AIR, COLD, HEAT, RADIATION);

    /** The part of the id after the mod. */
    public String path() {
        return id.substring(id.indexOf(':') + 1);
    }

    /** The key of its switch in the settings; the speed adds {@code -speed}. */
    public String settingKey() {
        return (id.startsWith(OURS_PREFIX) ? path() : id.replace(':', '.')) + "-danger";
    }

    private static void check(boolean right, String message) {
        if (!right) {
            throw new IllegalArgumentException(message);
        }
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Danger danger && id.equals(danger.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    private static Danger ours(
            String name,
            double secondsToFull,
            double firstSign,
            double harmPerSecond,
            Affliction effect,
            String opposite,
            boolean needsGas,
            boolean soon,
            boolean harms) {
        String warnings = "multiversaltale.warnings." + name + ".";
        return new Danger(
                OURS_PREFIX + name,
                "multiversaltale.places.danger." + name,
                secondsToFull,
                firstSign,
                harmPerSecond,
                Optional.ofNullable(effect),
                Optional.ofNullable(opposite).map(other -> OURS_PREFIX + other),
                needsGas,
                !name.equals("radiation"),
                new Texts(
                        warnings + "first_sign",
                        soon ? Optional.of(warnings + "soon") : Optional.empty(),
                        warnings + "harm",
                        harms ? Optional.of("multiversaltale.death." + name) : Optional.empty()));
    }
}
