package net.ofatech.multiversaltale.domain.model.sky;

/**
 * One season of a {@link SeasonSet}.
 *
 * @param id unique within its set, in small letters
 * @param name translation key or plain text
 * @param share how long it is compared with the others of its set
 * @param crops how fast crops grow under the open sky, from 0.1 to 5; 1 is Hytale's own speed
 */
public record Season(String id, String name, double share, double crops) {

    /** @throws IllegalArgumentException if a value is wrong */
    public Season {
        Check.that(id.matches("[a-z0-9_]+"), "id must be in small letters, without spaces");
        Check.that(!name.isBlank(), "name needs a text");
        Check.that(share > 0 && Double.isFinite(share), "share must be above zero");
        Check.that(crops >= 0.1 && crops <= 5, "crops must be from 0.1 to 5");
    }
}
