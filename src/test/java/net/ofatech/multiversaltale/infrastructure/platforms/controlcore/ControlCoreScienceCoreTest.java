package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkContext;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.RadiationOffers;
import net.ofatech.sciencecore.api.PlaceRadiation;
import net.ofatech.sciencecore.api.RadiationSuit;
import org.junit.jupiter.api.Test;

class ControlCoreScienceCoreTest {

    private final List<Link> links = new ArrayList<>();
    private final Map<Object, Object> offered = new HashMap<>();
    private final List<Runnable> stops = new ArrayList<>();
    private final List<String> calls = new ArrayList<>();
    private final UUID ana = UUID.randomUUID();
    private Consumer<UUID> adminClears;

    @Test
    void theLinkGivesScienceCoreThePlaceAndTheSuitAndHearsAClearedDose() {
        var subscription = ControlCoreScienceCore.offers(proxy(LinksApi.class), listener -> {
                    adminClears = listener;
                    return () -> calls.add("unheard");
                })
                .start(new RadiationOffers.Source() {
                    @Override
                    public Optional<Double> millisievertPerDay(PlayerId player) {
                        return Optional.of(player.value().equals(ana) ? 0.67 : 0);
                    }

                    @Override
                    public double suitCover(PlayerId player) {
                        return player.value().equals(ana) ? 0.5 : 0;
                    }

                    @Override
                    public void cleared(PlayerId player) {
                        calls.add("cleared " + player.value().equals(ana));
                    }
                });

        assertThat(links).singleElement().satisfies(link -> {
            assertThat(link.id()).isEqualTo("multiversaltale:sciencecore");
            assertThat(link.needs()).containsExactly(new Link.Needs("OFATech:ScienceCore", ""));
        });
        assertThat(offered).isEmpty();

        links.getFirst().start().accept(proxy(LinkContext.class));
        var player = net.ofatech.sciencecore.domain.model.PlayerId.of(ana);
        assertThat(((PlaceRadiation) offered.get(PlaceRadiation.class)).millisievertPerDay(player))
                .contains(0.67);
        assertThat(((RadiationSuit) offered.get(RadiationSuit.class)).cover(player, "sciencecore:cosmic"))
                .isEqualTo(0.5);
        adminClears.accept(ana);
        stops.forEach(Runnable::run);
        subscription.close();

        assertThat(calls).containsExactly("cleared true", "unheard", "closed");
    }

    private <T> T proxy(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (self, method, arguments) -> {
                    if (method.getName().equals("onStop")) {
                        stops.add((Runnable) arguments[0]);
                    }
                    if (method.getName().equals("offer")) {
                        offered.put(arguments[0], arguments[2]);
                    }
                    if (method.getName().equals("register")) {
                        links.add((Link) arguments[0]);
                        return (Subscription) () -> calls.add("closed");
                    }
                    return null;
                }));
    }
}
