package net.ofatech.helixcore.api;

/**
 * Only the part of HelixCore's API we call, to compile against: HelixCore is not published and its checkout cannot be
 * built beside ours. Never packaged. Keep the signatures as HelixCore has them.
 */
public interface HelixCoreApi {

    static HelixCoreApi get() {
        throw new IllegalStateException("A stub: HelixCore is not here");
    }

    FlagsApi flags();

    CalendarApi calendar();
}
