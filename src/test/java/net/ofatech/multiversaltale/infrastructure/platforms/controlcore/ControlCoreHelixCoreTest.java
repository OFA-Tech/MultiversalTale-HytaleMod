package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.ofatech.controlcore.api.Answers;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkContext;
import net.ofatech.controlcore.api.LinkStatus;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.event.DomainEvent;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.multiversaltale.api.ProgressSource;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class ControlCoreHelixCoreTest {

    private final List<Link> links = new ArrayList<>();
    private final List<Object> offered = new ArrayList<>();
    private final List<Runnable> stops = new ArrayList<>();
    private boolean closed;
    private boolean helixCoreIsThere;

    @Test
    void theLinkNeedsHelixCoreAndOnlyItsStartTouchesIt() throws InterruptedException {
        var subscription = ControlCoreHelixCore.offers(
                        api(), () -> {}, name -> HelixCoreCalls.has(name), body -> false, new RecordingLog())
                .start();

        assertThat(links).singleElement().satisfies(link -> {
            assertThat(link.id()).isEqualTo("multiversaltale:helixcore");
            assertThat(link.needs()).containsExactly(new Link.Needs("OFATech:HelixCore", ""));
        });
        assertThat(offered).isEmpty();

        links.getFirst().start().accept(context());

        assertThat(offered).hasSize(2);
        // HelixCore's classes are not here, which is as one that does not fit.
        assertThat(((net.ofatech.multiversaltale.api.SeasonCalendar) offered.get(1)).seasons())
                .isEmpty();
        var before = helixThreads();
        ((ProgressSource) offered.getFirst())
                .reached(new net.ofatech.multiversaltale.domain.model.PlayerId(UUID.randomUUID()), "first");
        var started = helixThreads();
        started.removeAll(before);
        assertThat(started).hasSize(1);
        stops.forEach(Runnable::run);
        for (Thread thread : started) {
            thread.join(2000);
            assertThat(thread.isAlive()).isFalse();
        }
        var after = ((ProgressSource) offered.getFirst())
                .reached(new net.ofatech.multiversaltale.domain.model.PlayerId(UUID.randomUUID()), "boss");
        assertThat(after).isEmpty();

        subscription.close();
        assertThat(closed).isTrue();
    }

    @Test
    void aFlagReadBeforeTheStopIsNoAnswerAfterIt() throws InterruptedException {
        ControlCoreHelixCore.offers(api(), () -> {}, name -> true, body -> false, new RecordingLog())
                .start();
        links.getFirst().start().accept(context());
        ProgressSource flags = (ProgressSource) offered.getFirst();
        var player = new net.ofatech.multiversaltale.domain.model.PlayerId(UUID.randomUUID());
        for (int i = 0; i < 100 && flags.reached(player, "boss").isEmpty(); i++) {
            Thread.sleep(10);
        }
        assertThat(flags.reached(player, "boss")).contains(true);

        stops.forEach(Runnable::run);

        assertThat(flags.reached(player, "boss")).isEmpty();
    }

    @Test
    void aHelixCoreThatDoesNotFitStopsTheLinkBeforeItOffersAnything() {
        ControlCoreHelixCore.offers(
                        api(),
                        () -> {
                            throw new NoSuchMethodError("calendar");
                        },
                        name -> false,
                        body -> false,
                        new RecordingLog())
                .start();

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> links.getFirst().start().accept(context()))
                .isInstanceOf(NoSuchMethodError.class);
        assertThat(offered).isEmpty();
    }

    @Test
    void creaturesAreAskedAboutOnlyWhileTheLinkRuns() {
        var offers = ControlCoreHelixCore.offers(api(), () -> {}, name -> false, body -> true, new RecordingLog());
        UUID wolf = UUID.randomUUID();
        var subscription = offers.start();
        assertThat(offers.answeredFor(wolf)).isFalse();
        links.getFirst().start().accept(context());
        assertThat(offers.answeredFor(wolf)).isTrue();
        stops.forEach(Runnable::run);
        assertThat(offers.answeredFor(wolf)).isFalse();
        subscription.close();
    }

    /** ControlCore starts a link inside register when the mod it needs was loaded first. */
    @Test
    void withHelixCoreLoadedFirstTheLinkRunsAtOnceAndAgainAfterItStoppedAndCameBack() {
        helixCoreIsThere = true;
        var offers = ControlCoreHelixCore.offers(api(), () -> {}, name -> false, body -> true, new RecordingLog());
        UUID wolf = UUID.randomUUID();
        var subscription = offers.start();
        assertThat(offered).hasSize(2);
        assertThat(offers.answeredFor(wolf)).isTrue();

        stops.forEach(Runnable::run);
        stops.clear();
        assertThat(offers.answeredFor(wolf)).isFalse();
        links.getFirst().start().accept(context());

        assertThat(offered).hasSize(4);
        assertThat(offers.answeredFor(wolf)).isTrue();
        stops.forEach(Runnable::run);
        subscription.close();
    }

    @Test
    void aCalendarThatDoesNotFitIsAskedOnceAndSaidOnce() {
        RecordingLog log = new RecordingLog();
        int[] asked = {0};
        var calendar = ControlCoreHelixCore.untilItDoesNotFit(
                () -> {
                    asked[0]++;
                    throw new NoSuchMethodError("seasons");
                },
                log);

        for (int i = 0; i < 3; i++) {
            assertThat(calendar.seasons()).isEmpty();
        }

        assertThat(asked[0]).isEqualTo(1);
        assertThat(log.lines).filteredOn(line -> line.startsWith("ERROR")).hasSize(1);
    }

    private static java.util.Set<Thread> helixThreads() {
        return Thread.getAllStackTraces().keySet().stream()
                .filter(thread -> thread.getName().equals("MultiversalTale-HelixCore"))
                .collect(java.util.stream.Collectors.toSet());
    }

    private LinksApi api() {
        return new LinksApi() {
            @Override
            public LinksApi actingFor(PlayerId player) {
                return this;
            }

            @Override
            public Subscription register(Link link) {
                links.add(link);
                if (helixCoreIsThere) {
                    link.start().accept(context());
                }
                return () -> closed = true;
            }

            @Override
            public List<LinkStatus> list() {
                return List.of();
            }

            @Override
            public <S, R> Optional<R> askFirst(Class<S> service, Function<? super S, ? extends R> question) {
                return Optional.empty();
            }

            @Override
            public <S, R> Answers<R> askAll(Class<S> service, Function<? super S, ? extends R> question) {
                throw new UnsupportedOperationException();
            }
        };
    }

    private LinkContext context() {
        return new LinkContext() {
            @Override
            public <E extends DomainEvent> void subscribe(Class<E> type, Consumer<? super E> listener) {}

            @Override
            public <S> void offer(Class<S> service, int priority, S provider) {
                offered.add(provider);
            }

            @Override
            public void run(Runnable work) {
                work.run();
            }

            @Override
            public void onStop(Runnable cleanup) {
                stops.add(cleanup);
            }
        };
    }
}
