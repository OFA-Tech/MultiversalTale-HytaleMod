package net.ofatech.multiversaltale.domain.model;

/** Our own entries have no switch and win ties, so no other mod may add under our id. */
public final class ModIds {

    public static final String OURS = "multiversaltale";
    public static final String REFUSED = "the mod id " + OURS + " is ours";

    private ModIds() {}

    public static void refuseOurs(String modId) {
        if (OURS.equals(modId)) {
            throw new IllegalArgumentException(REFUSED);
        }
    }
}
