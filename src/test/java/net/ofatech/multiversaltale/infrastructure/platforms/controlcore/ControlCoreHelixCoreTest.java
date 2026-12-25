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

    @Test
    void theLinkNeedsHelixCoreAndOnlyItsStartTouchesIt() {
        var subscription =
                ControlCoreHelixCore.offers(api(), () -> {}, new RecordingLog()).start();

        assertThat(links).singleElement().satisfies(link -> {
            assertThat(link.id()).isEqualTo("multiversaltale:helixcore");
            assertThat(link.needs()).containsExactly(new Link.Needs("OFATech:HelixCore", ""));
        });
        assertThat(offered).isEmpty();

        links.getFirst().start().accept(context());

        assertThat(offered).hasSize(2);
        stops.forEach(Runnable::run);
        var after = ((ProgressSource) offered.getFirst())
                .reached(new net.ofatech.multiversaltale.domain.model.PlayerId(UUID.randomUUID()), "boss");
        assertThat(after).isEmpty();

        subscription.close();
        assertThat(closed).isTrue();
    }

    @Test
    void aHelixCoreThatDoesNotFitStopsTheLinkBeforeItOffersAnything() {
        ControlCoreHelixCore.offers(
                        api(),
                        () -> {
                            throw new NoSuchMethodError("calendar");
                        },
                        new RecordingLog())
                .start();

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> links.getFirst().start().accept(context()))
                .isInstanceOf(NoSuchMethodError.class);
        assertThat(offered).isEmpty();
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
