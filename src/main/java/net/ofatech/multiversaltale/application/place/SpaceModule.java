package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Drift;
import net.ofatech.multiversaltale.domain.model.space.SpaceState;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.SpaceDisplay;
import net.ofatech.multiversaltale.domain.ports.game.SpaceScreen;
import net.ofatech.multiversaltale.domain.ports.game.Translations;

/** A player's own state out there, on a page that follows it. */
@AutoService(FeatureModule.class)
public final class SpaceModule implements FeatureModule {

    private final Bodies bodies;
    private final DriftModule drifting;
    private final DangerModule dangers;
    private final Dangers registry;
    private final CallModule calls;
    private final SpaceDisplay display;
    private final Translations translations;
    private final Map<PlayerId, Screen> open = new ConcurrentHashMap<>();
    private Subscription leaving = () -> {};

    public SpaceModule(
            Bodies bodies,
            DriftModule drifting,
            DangerModule dangers,
            Dangers registry,
            CallModule calls,
            SpaceDisplay display,
            Translations translations) {
        this.bodies = bodies;
        this.drifting = drifting;
        this.dangers = dangers;
        this.registry = registry;
        this.calls = calls;
        this.display = display;
        this.translations = translations;
    }

    @Override
    public void setup(ModuleContext context) {
        bodies.everySecond(body -> {
            Screen screen = open.get(body.player());
            if (screen != null) {
                screen.refresh();
            }
        });
        leaving = context.events()
                .subscribe(PlayerLeft.class, event -> open.remove(event.player().id()));
    }

    @Override
    public void shutdown() {
        leaving.close();
        open.clear();
    }

    void open(PlayerId player) {
        Screen screen = new Screen(player);
        open.put(player, screen);
        display.open(player, screen);
    }

    SpaceState state(PlayerId player) {
        Map<String, Double> meters = new HashMap<>();
        dangers.now(player).forEach((id, meter) -> meters.put(id, meter.level()));
        Optional<Drift> drift = drifting.drift(player);
        Optional<Vec> home = drifting.home(player);
        return new SpaceState(
                Map.copyOf(meters),
                calls.gasPercent(player),
                drift.isEmpty()
                        ? OptionalDouble.empty()
                        : OptionalDouble.of(drift.get().speed().length()),
                drift.isEmpty() || home.isEmpty()
                        ? OptionalDouble.empty()
                        : OptionalDouble.of(
                                home.get().minus(drift.get().position()).length()));
    }

    private List<String> lines(PlayerId player) {
        SpaceState now = state(player);
        List<String> lines = new ArrayList<>();
        for (Danger danger : registry.all()) {
            Double level = now.meters().get(danger.id());
            if (level != null) {
                lines.add(translations.text(player, danger.title()) + " " + Math.round(level * 100) + "%");
            }
        }
        now.gasPercent().ifPresent(gas -> lines.add(line(player, "suit.gas", gas)));
        now.speed().ifPresent(speed -> lines.add(line(player, "suit.speed", Math.round(speed * 10) / 10.0)));
        now.distance().ifPresent(far -> lines.add(line(player, "suit.distance", Math.round(far))));
        return lines.isEmpty()
                ? List.of(translations.text(player, "multiversaltale.space.nothing"))
                : List.copyOf(lines);
    }

    private String line(PlayerId player, String key, Object number) {
        return translations.text(player, "multiversaltale." + key).replace("{n}", String.valueOf(number));
    }

    private final class Screen implements SpaceScreen {

        private final PlayerId player;
        private List<String> shown = List.of();
        private Consumer<List<String>> listener = lines -> {};

        private Screen(PlayerId player) {
            this.player = player;
        }

        @Override
        public synchronized List<String> view() {
            shown = lines(player);
            return shown;
        }

        @Override
        public synchronized void onChange(Consumer<List<String>> told) {
            listener = told;
        }

        @Override
        public void closed() {
            open.remove(player, this);
        }

        private synchronized void refresh() {
            List<String> next = lines(player);
            if (!next.equals(shown)) {
                shown = next;
                listener.accept(next);
            }
        }
    }
}
