package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.ofatech.controlcore.api.Answers;
import net.ofatech.controlcore.api.Link;
import net.ofatech.controlcore.api.LinkStatus;
import net.ofatech.controlcore.api.LinksApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.multiversaltale.api.AirMaker;
import net.ofatech.multiversaltale.api.AirTight;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import org.junit.jupiter.api.Test;

class ControlCoreAirServicesTest {

    private static final Cell MACHINE = new Cell(1, 2, 3);

    @Test
    void withoutOtherModsThereIsNoAnswer() {
        var services = new ControlCoreAirServices(new Offers(Map.of()));

        assertThat(services.holdsAir("Rock")).isEmpty();
        assertThat(services.airLimit("moon", MACHINE)).isEmpty();
    }

    @Test
    void everyModAnswersAboutABlock() {
        AirTight yes = block -> Tightness.YES;
        AirTight no = block -> Tightness.NO;

        assertThat(new ControlCoreAirServices(new Offers(Map.of(AirTight.class, List.of(yes, no)))).holdsAir("Rock"))
                .containsExactly(Tightness.YES, Tightness.NO);
    }

    @Test
    void theModThatRunsTheMachineAnswersForIt() {
        AirMaker notMine = (world, machine) -> Optional.empty();
        AirMaker off = (world, machine) -> Optional.of(0);
        AirMaker mine = (world, machine) -> Optional.of(machine.equals(MACHINE) && world.equals("moon") ? 500 : 1);

        assertThat(new ControlCoreAirServices(new Offers(Map.of(AirMaker.class, List.of(notMine, off, mine))))
                        .airLimit("moon", MACHINE))
                .contains(500);
        assertThat(new ControlCoreAirServices(new Offers(Map.of(AirMaker.class, List.of(notMine))))
                        .airLimit("moon", MACHINE))
                .isEmpty();
    }

    private record Offers(Map<Class<?>, List<?>> offers) implements LinksApi {

        @Override
        public LinksApi actingFor(PlayerId player) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Subscription register(Link link) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<LinkStatus> list() {
            return List.of();
        }

        @Override
        public <S, R> Optional<R> askFirst(Class<S> service, Function<? super S, ? extends R> question) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <S, R> Answers<R> askAll(Class<S> service, Function<? super S, ? extends R> question) {
            return new Answers<>(
                    offers.getOrDefault(service, List.of()).stream()
                            .<R>map(offer -> question.apply(service.cast(offer)))
                            .toList(),
                    List.of());
        }
    }
}
