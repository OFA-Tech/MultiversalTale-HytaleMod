package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.multiversaltale.api.SeasonCalendar;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;
import net.ofatech.multiversaltale.domain.ports.game.WrittenCalendar;

record ControlCoreWrittenCalendar(LinksApi links) implements WrittenCalendar {

    static WrittenCalendar connect() {
        return new ControlCoreWrittenCalendar(ControlCoreApi.get().links());
    }

    @Override
    public List<CalendarSeason> seasons() {
        return links.askAll(SeasonCalendar.class, SeasonCalendar::seasons).values().stream()
                .filter(written -> !written.isEmpty())
                .findFirst()
                .orElse(List.of());
    }
}
