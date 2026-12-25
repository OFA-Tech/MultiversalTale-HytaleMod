package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static java.lang.invoke.MethodType.methodType;

import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.UUID;
import net.ofatech.helixcore.api.CalendarApi;
import net.ofatech.helixcore.api.FlagsApi;
import net.ofatech.helixcore.api.HelixCoreApi;
import net.ofatech.helixcore.domain.model.individual.Individual;
import net.ofatech.helixcore.domain.model.world.Calendar;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;

/** The only class that names HelixCore's types: touch it only from the link with HelixCore. */
final class HelixCoreCalls {

    private HelixCoreCalls() {}

    /**
     * Looks up everything we call, so that a HelixCore that does not fit switches the link off with the reason, before
     * it does anything.
     *
     * @throws LinkageError if something is missing or has another signature
     */
    static void resolve() {
        MethodHandles.Lookup look = MethodHandles.publicLookup();
        try {
            look.findStatic(HelixCoreApi.class, "get", methodType(HelixCoreApi.class));
            look.findVirtual(HelixCoreApi.class, "flags", methodType(FlagsApi.class));
            look.findVirtual(FlagsApi.class, "has", methodType(boolean.class, String.class));
            look.findVirtual(HelixCoreApi.class, "calendar", methodType(CalendarApi.class));
            look.findVirtual(CalendarApi.class, "seasons", methodType(List.class));
            look.findVirtual(Calendar.Season.class, "name", methodType(String.class));
            look.findVirtual(Calendar.Season.class, "days", methodType(int.class));
        } catch (NoSuchMethodException | IllegalAccessException e) {
            throw new NoSuchMethodError("This HelixCore does not fit: " + e.getMessage());
        }
    }

    /** Can wait for HelixCore to write a file, so never call it from a turn. */
    static boolean has(String flag) {
        return HelixCoreApi.get().flags().has(flag);
    }

    /**
     * Only named summons and adopted creatures: HelixCore's API does not say who answers for the others. A HelixCore
     * without this call keeps the rest of the link.
     */
    static boolean answeredFor(UUID body) {
        try {
            return HelixCoreApi.get()
                    .individuals()
                    .findByBody(body)
                    .map(Individual::owner)
                    .isPresent();
        } catch (LinkageError e) {
            return false;
        }
    }

    /** Answered from HelixCore's memory. Empty with no calendar. */
    static List<CalendarSeason> seasons() {
        return ours(HelixCoreApi.get().calendar().seasons());
    }

    static List<CalendarSeason> ours(List<Calendar.Season> theirs) {
        return theirs.stream()
                .map(season -> new CalendarSeason(season.name(), season.days()))
                .toList();
    }
}
