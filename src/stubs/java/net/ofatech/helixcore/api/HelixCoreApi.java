package net.ofatech.helixcore.api;

/**
 * Only the part of HelixCore's API we call, to compile against, so our build and CI need no HelixCore checkout. Never
 * packaged. Keep the signatures as HelixCore has them (copied from its feat/several-groups at 9e70a6f; answererOf from 0d2a259).
 */
public interface HelixCoreApi {

    static HelixCoreApi get() {
        throw new IllegalStateException("A stub: HelixCore is not here");
    }

    FlagsApi flags();

    CalendarApi calendar();

    IndividualsApi individuals();

    StandingsApi standings();
}
