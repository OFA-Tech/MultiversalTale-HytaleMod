package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkContext;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.multiversaltale.api.ProgressSource;
import net.ofatech.multiversaltale.api.SeasonCalendar;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.HelixCoreOffers;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** The link with HelixCore, with its own switch for admins. ControlCore starts it only while HelixCore is there. */
final class ControlCoreHelixCore {

    private ControlCoreHelixCore() {}

    static HelixCoreOffers connect(Log log) {
        // Only these lambdas' bodies name HelixCore, through a class of its own.
        return offers(
                ControlCoreApi.get().links(),
                () -> HelixCoreCalls.resolve(),
                name -> HelixCoreCalls.has(name),
                body -> HelixCoreCalls.answeredFor(body),
                log);
    }

    static HelixCoreOffers offers(
            LinksApi links, Runnable fits, Predicate<String> has, Predicate<UUID> answered, Log log) {
        AtomicBoolean running = new AtomicBoolean();
        Supplier<Subscription> start = () -> {
            var link = links.register(new Link(
                    "multiversaltale:helixcore",
                    Text.key("multiversaltale.links.helixcore", "Link with HelixCore"),
                    Text.key(
                            "multiversaltale.links.helixcore.desc",
                            "A zone ends when HelixCore has set the flag its \"until\" names, and HelixCore's calendar decides the season in the main world."),
                    List.of(new Link.Needs("OFATech:HelixCore", "")),
                    context -> {
                        // Before anything is offered: a link that fails after offering counts as a broken calendar.
                        fits.run();
                        start(context, has, log);
                        running.set(true);
                        context.onStop(() -> running.set(false));
                    }));
            return link::close;
        };
        return new HelixCoreOffers() {
            @Override
            public Subscription start() {
                return start.get();
            }

            @Override
            public boolean answeredFor(UUID body) {
                return running.get() && answered.test(body);
            }

            @Override
            public Optional<Double> standing(PlayerId player, String id) {
                return running.get() ? HelixCoreCalls.standing(player, id) : Optional.empty();
            }

            @Override
            public Optional<Set<String>> registeredStandings() {
                return running.get() ? HelixCoreCalls.registeredStandings() : Optional.empty();
            }
        };
    }

    static SeasonCalendar untilItDoesNotFit(SeasonCalendar calendar, Log log) {
        AtomicBoolean gone = new AtomicBoolean();
        return () -> {
            if (!gone.get()) {
                try {
                    return calendar.seasons();
                } catch (LinkageError e) {
                    gone.set(true);
                    log.error("HelixCore does not fit, so its calendar is not asked again", e);
                }
            }
            return List.of();
        };
    }

    private static void start(LinkContext link, Predicate<String> has, Log log) {
        ExecutorService aside = Executors.newSingleThreadExecutor(work -> {
            Thread thread = new Thread(work, "MultiversalTale-HelixCore");
            thread.setDaemon(true);
            return thread;
        });
        FlagCopy flags = new FlagCopy(has, aside, System::nanoTime, log);
        link.offer(ProgressSource.class, 0, flags);
        link.offer(SeasonCalendar.class, 0, untilItDoesNotFit(() -> HelixCoreCalls.seasons(), log));
        link.onStop(() -> {
            flags.stop();
            aside.shutdownNow();
        });
    }
}
