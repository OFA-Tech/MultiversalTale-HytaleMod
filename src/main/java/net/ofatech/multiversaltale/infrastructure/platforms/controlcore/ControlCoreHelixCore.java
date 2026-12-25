package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkContext;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.api.ProgressSource;
import net.ofatech.multiversaltale.api.SeasonCalendar;
import net.ofatech.multiversaltale.domain.model.sky.CalendarSeason;
import net.ofatech.multiversaltale.domain.ports.game.HelixCoreOffers;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The link with HelixCore, with its own switch for admins. ControlCore starts it only while HelixCore is there. */
final class ControlCoreHelixCore {

    private ControlCoreHelixCore() {}

    static HelixCoreOffers connect(Log log) {
        return offers(ControlCoreApi.get().links(), log);
    }

    static HelixCoreOffers offers(LinksApi links, Log log) {
        return () -> {
            var link = links.register(new Link(
                    "multiversaltale:helixcore",
                    Text.key("multiversaltale.links.helixcore", "Link with HelixCore"),
                    Text.key(
                            "multiversaltale.links.helixcore.desc",
                            "A zone ends when HelixCore has set the flag its \"until\" names, and HelixCore's calendar decides the season in the main world."),
                    List.of(new Link.Needs("OFATech:HelixCore", "")),
                    context -> start(context, log)));
            return link::close;
        };
    }

    private static List<CalendarSeason> seasons(Log log) {
        try {
            return HelixCoreCalls.seasons();
        } catch (LinkageError e) {
            // An older HelixCore with no calendar; the link starts once, so this is not asked often.
            return List.of();
        }
    }

    private static void start(LinkContext link, Log log) {
        ExecutorService aside = Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "MultiversalTale-HelixCore");
            thread.setDaemon(true);
            return thread;
        });
        // Only this lambda's body names HelixCore, through a class of its own.
        link.offer(
                ProgressSource.class, 0, new FlagCopy(name -> HelixCoreCalls.has(name), aside, System::nanoTime, log));
        link.offer(SeasonCalendar.class, 0, () -> seasons(log));
        link.onStop(aside::shutdownNow);
    }
}
