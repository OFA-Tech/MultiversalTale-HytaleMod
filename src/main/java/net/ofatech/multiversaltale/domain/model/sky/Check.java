package net.ofatech.multiversaltale.domain.model.sky;

/** Refuses wrong entries of addons and admins. Every message starts with the field that is wrong. */
final class Check {

    private Check() {}

    static void that(boolean right, String message) {
        if (!right) {
            throw new IllegalArgumentException(message);
        }
    }

    static void id(String id, String field) {
        that(
                id != null && id.matches("[a-z0-9_]+:[a-z0-9_]+"),
                field + " must look like mod:name, in small letters, not " + id);
    }
}
