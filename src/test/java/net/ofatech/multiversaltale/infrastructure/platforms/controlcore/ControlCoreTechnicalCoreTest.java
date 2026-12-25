package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkContext;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.event.Subscription;
import org.junit.jupiter.api.Test;

class ControlCoreTechnicalCoreTest {

    private final List<Link> links = new ArrayList<>();
    private final List<Runnable> stops = new ArrayList<>();
    private final List<String> calls = new ArrayList<>();

    @Test
    void theLinkNeedsTechnicalCoreAndOnlyItsStartTouchesIt() {
        var subscription = ControlCoreTechnicalCore.offers(proxy(LinksApi.class), strength -> {
                    calls.add("added " + strength.applyAsDouble("moon"));
                    return () -> calls.add("removed");
                })
                .start(world -> 0.5);

        assertThat(links).singleElement().satisfies(link -> {
            assertThat(link.id()).isEqualTo("multiversaltale:technicalcore");
            assertThat(link.needs()).containsExactly(new Link.Needs("OFATech:TechnicalCore", ""));
        });
        assertThat(calls).isEmpty();

        links.getFirst().start().accept(proxy(LinkContext.class));
        stops.forEach(Runnable::run);
        subscription.close();

        assertThat(calls).containsExactly("added 0.5", "removed", "closed");
    }

    private <T> T proxy(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (self, method, arguments) -> {
                    if (method.getName().equals("onStop")) {
                        stops.add((Runnable) arguments[0]);
                    }
                    if (method.getName().equals("register")) {
                        links.add((Link) arguments[0]);
                        return (Subscription) () -> calls.add("closed");
                    }
                    return null;
                }));
    }
}
