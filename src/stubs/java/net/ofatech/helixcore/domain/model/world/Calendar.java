package net.ofatech.helixcore.domain.model.world;

/** Only the season we read, see HelixCoreApi. */
public record Calendar() {

    public record Season(String name, int days) {}
}
