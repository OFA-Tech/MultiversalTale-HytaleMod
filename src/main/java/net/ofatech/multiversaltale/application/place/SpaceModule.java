package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.danger.Danger;
import net.ofatech.multiversaltale.domain.model.danger.DangerNow;
import net.ofatech.multiversaltale.domain.model.space.Drift;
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

    private List<String> lines(PlayerId player) {
        List<String> lines = new ArrayList<>();
        Map<String, DangerNow> now = dangers.now(player);
        for (Danger danger : registry.all()) {
            DangerNow meter = now.get(danger.id());
            if (meter != null) {
                lines.add(translations.text(player, danger.title()) + " " + Math.round(meter.level() * 100) + "%");
            }
        }
        calls.gasPercent(player).ifPresent(gas -> lines.add(line(player, "suit.gas", gas)));
        drifting.drift(player)
                .map(Drift::speed)
                .ifPresent(speed -> lines.add(line(player, "suit.speed", Math.round(speed.length() * 10) / 10.0)));
        drifting.drift(player)
                .ifPresent(drift -> drifting.home(player)
                        .ifPresent(home -> lines.add(line(
                                player,
                                "suit.distance",
                                Math.round(home.minus(drift.position()).length())))));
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
