package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import java.util.Optional;
import net.ofatech.controlcore.api.Answers;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.SeasonCalendar;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;
import net.ofatech.multiversaltale.domain.ports.game.WrittenCalendar;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/**
 * Of several calendars the one ControlCore asks first wins: the higher priority, then the mod id first in the alphabet.
 */
final class ControlCoreWrittenCalendar implements WrittenCalendar {

    private final LinksApi links;
    private final Log log;
    private String winner;
    private boolean warned;

    ControlCoreWrittenCalendar(LinksApi links, Log log) {
        this.links = links;
        this.log = log;
    }

    static WrittenCalendar connect(Log log) {
        return new ControlCoreWrittenCalendar(ControlCoreApi.get().links(), log);
    }

    private record Written(String by, List<CalendarSeason> seasons) {}

    /** @throws IllegalStateException if the calendar in use could not be read, which is not the same as none */
    @Override
    public List<CalendarSeason> seasons() {
        // Copied inside the question: null or a null season counts against that mod's link.
        Answers<Written> answers = links.askAll(
                SeasonCalendar.class, each -> new Written(each.getClass().getName(), List.copyOf(each.seasons())));
        return choose(answers);
    }

    /** Locked apart from the asking, so no lock of ours is held while another mod answers. */
    private synchronized List<CalendarSeason> choose(Answers<Written> answers) {
        List<Written> written = answers.values().stream()
                .filter(each -> !each.seasons().isEmpty())
                .toList();
        if (written.size() > 1 && !warned) {
            warned = true;
            log.warn("More than one mod has a calendar; only one of them decides the season");
        }
        Optional<Written> chosen = written.stream().findFirst();
        if (!answers.failedLinks().isEmpty()) {
            // The one in use may be the one that failed, so nobody else takes over.
            if (winner != null) {
                chosen = written.stream()
                        .filter(each -> each.by().equals(winner))
                        .findFirst();
            }
            if (chosen.isEmpty()) {
                throw new IllegalStateException("A season calendar could not be read: " + answers.failedLinks());
            }
        }
        winner = chosen.map(Written::by).orElse(null);
        return chosen.map(Written::seasons).orElse(List.of());
    }
}
