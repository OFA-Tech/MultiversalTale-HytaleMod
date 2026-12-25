package net.ofatech.helixcore.domain.model.world;

/** Only the season we read, see HelixCoreApi. */
public final class Calendar {

    private Calendar() {}

    public record Season(String name, int days) {}
}
