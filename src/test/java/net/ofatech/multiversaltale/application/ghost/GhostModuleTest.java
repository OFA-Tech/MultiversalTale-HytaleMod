package net.ofatech.multiversaltale.application.ghost;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.application.event.DomainEventBus;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.domain.event.DomainEvent;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.domain.model.place.PlaceSheet;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventAsker;
import net.ofatech.multiversaltale.domain.ports.game.Claims;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Death;
import net.ofatech.multiversaltale.domain.ports.game.GhostBodies.Ghost;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;
import net.ofatech.multiversaltale.domain.ports.platform.Capabilities;
import net.ofatech.multiversaltale.fakes.RealPlaceSettings;
import net.ofatech.multiversaltale.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** Ghost range and minutes through GhostModule, which builds its rules from the real settings. */
class GhostModuleTest {

    private static final Spot HOME = new Spot("moon", 0, 100, 0);

    private final PlayerId player = new PlayerId(UUID.randomUUID());

    private static final class Module {
        final Consumer<Death> entered;
        final Consumer<Ghost> turn;
        final GhostModule module;

        Module(Consumer<Death> entered, Consumer<Ghost> turn, GhostModule module) {
            this.entered = entered;
            this.turn = turn;
            this.module = module;
        }
    }

    private Module startWith(RealPlaceSettings real) {
        Places places =
                Places.withoutOwners(() -> new PlaceCatalog(List.<PlaceSheet>of(), List.<PlaceCatalog.Problem>of()));
        GhostBodiesStub bodies = new GhostBodiesStub();
        DomainEventBus events = new DomainEventBus(new RecordingLog());
        EventAsker entering = new EventAsker() {
            @Override
            public <E extends DomainEvent> boolean cancelledNow(
                    java.lang.Class<E> type,
                    java.util.function.Supplier<E> event,
                    java.util.function.Predicate<E> cancelled) {
                return events.cancelledNow(type, event, cancelled);
            }

            @Override
            public <E extends DomainEvent> CompletableFuture<Optional<String>> ask(
                    java.lang.Class<E> type,
                    java.util.function.Supplier<E> event,
                    java.util.function.Function<E, Optional<String>> reason) {
                return events.ask(type, event, reason);
            }
        };
        GhostModule module = new GhostModule(bodies, events, entering, places);
        ModuleContext context = new ModuleContext(new CapabilitiesStub(real.settings), null, events, null, null);
        module.setup(context);
        module.start(context);
        return new Module(bodies.entered, bodies.turn, module);
    }

    private static final class CapabilitiesStub implements Capabilities {
        private final PlaceSettings settings;

        CapabilitiesStub(PlaceSettings settings) {
            this.settings = settings;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> Optional<T> find(Class<T> capability) {
            if (capability == PlaceSettings.class) {
                return Optional.of((T) settings);
            }
            if (capability == PlayerKeep.class) {
                return Optional.of((T) new FakeKeep());
            }
            if (capability == Claims.class) {
                return Optional.of((T) (Claims) (who, spot) -> true);
            }
            return Optional.empty();
        }
    }

    private static final class FakeKeep implements PlayerKeep {
        @Override
        public java.util.Map<String, Double> read(PlayerId player, String key) {
            return java.util.Map.of();
        }

        @Override
        public void write(PlayerId player, String key, java.util.Map<String, Double> numbers) {}

        @Override
        public void flush() {}
    }

    private static final class GhostBodiesStub implements GhostBodies {
        Consumer<Death> entered;
        Consumer<Ghost> turn;

        @Override
        public void onDeath(Predicate<Death> becomesGhost, Consumer<Death> entered, Consumer<Death> notedRealm) {
            this.entered = entered;
        }

        @Override
        public void onLost(Consumer<PlayerId> listener) {}

        @Override
        public void everySecond(Consumer<Ghost> turn) {
            this.turn = turn;
        }

        @Override
        public void atJoin(Predicate<PlayerId> wasGhost) {}

        @Override
        public CompletableFuture<Boolean> revive(PlayerId who, Runnable out) {
            return CompletableFuture.completedFuture(true);
        }

        @Override
        public boolean online(PlayerId who) {
            return true;
        }

        @Override
        public void release() {}
    }

    private static final class GhostStub implements Ghost {
        final PlayerId player;
        Spot at;
        boolean revived;

        GhostStub(PlayerId player, Spot at) {
            this.player = player;
            this.at = at;
        }

        @Override
        public PlayerId player() {
            return player;
        }

        @Override
        public Spot at() {
            return at;
        }

        @Override
        public void moveTo(Spot to) {
            at = to;
        }

        @Override
        public void revive(Runnable out) {
            revived = true;
            out.run();
        }
    }

    @Test
    void ghostRange8PullsBackBut32LetsItStay() {
        // Range 8 first: a ghost 9 blocks from home is pulled back to where it died.
        RealPlaceSettings tight = new RealPlaceSettings();
        tight.stored.put("multiversaltale:ghosts", true);
        tight.stored.put("multiversaltale:ghost-range", 8);
        tight.stored.put("multiversaltale:ghost-minutes", 0);
        Module narrow = startWith(tight);

        narrow.entered.accept(new Death(player, HOME, false, null));
        GhostStub ghost = new GhostStub(player, new Spot(HOME.world(), HOME.x() + 9, HOME.y(), HOME.z()));
        narrow.turn.accept(ghost);
        assertThat(ghost.at).isEqualTo(HOME);

        // Range 32: the same spot is within reach, so the ghost stays where it is.
        RealPlaceSettings wide = new RealPlaceSettings();
        wide.stored.put("multiversaltale:ghosts", true);
        wide.stored.put("multiversaltale:ghost-range", 32);
        wide.stored.put("multiversaltale:ghost-minutes", 0);
        Module broad = startWith(wide);

        broad.entered.accept(new Death(player, HOME, false, null));
        GhostStub far = new GhostStub(player, new Spot(HOME.world(), HOME.x() + 9, HOME.y(), HOME.z()));
        broad.turn.accept(far);
        assertThat(far.at).isEqualTo(new Spot(HOME.world(), HOME.x() + 9, HOME.y(), HOME.z()));
    }

    @Test
    void ghostMinutes2RevivesAfter120ButNotAfter60() {
        RealPlaceSettings real = new RealPlaceSettings();
        real.stored.put("multiversaltale:ghosts", true);
        real.stored.put("multiversaltale:ghost-range", 128);
        real.stored.put("multiversaltale:ghost-minutes", 2);
        Module module = startWith(real);

        module.entered.accept(new Death(player, HOME, false, null));
        GhostStub ghost = new GhostStub(player, HOME);
        // Two minutes = 120 seconds: still a ghost after 60 turns.
        for (int second = 0; second < 60; second++) {
            module.turn.accept(ghost);
        }
        assertThat(ghost.revived).isFalse();
        assertThat(module.module.isGhost(player)).isTrue();

        // One minute = 60 seconds: the next turn ends it.
        real.stored.put("multiversaltale:ghost-minutes", 1);
        module.turn.accept(ghost);
        assertThat(ghost.revived).isTrue();
        assertThat(module.module.isGhost(player)).isFalse();
    }
}
