package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static java.lang.invoke.MethodType.methodType;

import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.ofatech.helixcore.api.CalendarApi;
import net.ofatech.helixcore.api.FlagsApi;
import net.ofatech.helixcore.api.HelixCoreApi;
import net.ofatech.helixcore.api.IndividualsApi;
import net.ofatech.helixcore.api.StandingsApi;
import net.ofatech.helixcore.domain.model.progress.Standing;
import net.ofatech.helixcore.domain.model.world.Calendar;
import net.ofatech.multiversaltale.domain.model.PlayerId;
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

    /** Whether a player or a group answers for this creature. A HelixCore without this call keeps the rest of the link. */
    static boolean answeredFor(UUID body) {
        return answeredFor(() -> HelixCoreApi.get().individuals(), body);
    }

    static boolean answeredFor(Supplier<IndividualsApi> individuals, UUID body) {
        try {
            return individuals.get().answererOf(body).isPresent();
        } catch (LinkageError e) {
            return false;
        }
    }

    /** The player's standing for this id, or empty when HelixCore is missing, too old, or the standing is not
     *  registered. A HelixCore without StandingsApi keeps the rest of the link. */
    static Optional<Double> standing(PlayerId player, String id) {
        return standing(HelixCoreApi::get, player, id);
    }

    static Optional<Double> standing(Supplier<HelixCoreApi> api, PlayerId player, String id) {
        try {
            StandingsApi standings = api.get().standings();
            boolean registered =
                    standings.registered().stream().map(Standing::id).anyMatch(id::equals);
            if (!registered) {
                return Optional.empty();
            }
            return Optional.of(standings.of(new net.ofatech.controlcore.domain.model.PlayerId(player.value()), id));
        } catch (LinkageError | RuntimeException e) {
            return Optional.empty();
        }
    }

    /** The ids of every standing HelixCore has registered, or empty when HelixCore cannot answer
     *  (link not running, API too old, or the call throws). */
    static Optional<Set<String>> registeredStandings() {
        try {
            return Optional.of(HelixCoreApi.get().standings().registered().stream()
                    .map(Standing::id)
                    .collect(Collectors.toSet()));
        } catch (LinkageError | RuntimeException e) {
            return Optional.empty();
        }
    }

    /** Answered from HelixCore's memory. Empty with no calendar. */
    static List<CalendarSeason> seasons() {
        return seasons(HelixCoreApi.get()::calendar);
    }

    static List<CalendarSeason> seasons(Supplier<CalendarApi> calendar) {
        return ours(calendar.get().seasons());
    }

    static List<CalendarSeason> ours(List<Calendar.Season> theirs) {
        return theirs.stream()
                .map(season -> new CalendarSeason(season.name(), season.days()))
                .toList();
    }
}
