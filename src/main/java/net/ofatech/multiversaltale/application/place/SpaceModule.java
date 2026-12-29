package net.ofatech.multiversaltale.application.place;

import com.google.auto.service.AutoService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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
import net.ofatech.multiversaltale.domain.model.place.PlacesView;
import net.ofatech.multiversaltale.domain.model.place.Vec;
import net.ofatech.multiversaltale.domain.model.space.Drift;
import net.ofatech.multiversaltale.domain.model.space.SpaceState;
import net.ofatech.multiversaltale.domain.model.space.SpaceView;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.Messenger;
import net.ofatech.multiversaltale.domain.ports.game.SpaceDisplay;
import net.ofatech.multiversaltale.domain.ports.game.SpaceScreen;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.ports.system.Clock;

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
    private final PlacesModule places;
    private final GiveUpModule givingUp;
    private final Messenger messenger;
    private final Clock clock;
    private final Map<PlayerId, Screen> open = new ConcurrentHashMap<>();
    private Subscription leaving = () -> {};

    public SpaceModule(
            Bodies bodies,
            DriftModule drifting,
            DangerModule dangers,
            Dangers registry,
            CallModule calls,
            SpaceDisplay display,
            Translations translations,
            PlacesModule places,
            GiveUpModule givingUp,
            Messenger messenger,
            Clock clock) {
        this.places = places;
        this.givingUp = givingUp;
        this.messenger = messenger;
        this.clock = clock;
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

    private Optional<SpaceView.Ways> ways(PlayerId player) {
        if (!givingUp.stranded(player)) {
            return Optional.empty();
        }
        return Optional.of(new SpaceView.Ways(
                calls.hasGroup(player)
                        ? Optional.of(button(player, "call:group", "places.call.group"))
                        : Optional.empty(),
                button(player, "call:near", "places.call.near"),
                places.survivorReturn(player)));
    }

    private PlacesView.Button button(PlayerId player, String action, String key) {
        return new PlacesView.Button(action, translations.text(player, "multiversaltale." + key), true);
    }

    private final class Screen implements SpaceScreen {

        private final PlayerId player;
        private final GiveUpHold held;
        private SpaceView shown;
        private String note = "";
        private Consumer<SpaceView> listener = view -> {};

        private Screen(PlayerId player) {
            this.player = player;
            this.held = new GiveUpHold(clock, givingUp);
        }

        @Override
        public synchronized SpaceView view() {
            shown = new SpaceView(lines(player), ways(player), false, note);
            return shown;
        }

        @Override
        public synchronized void onChange(Consumer<SpaceView> told) {
            listener = told;
        }

        /** Each does what its /space command does, which checks everything again. */
        @Override
        public synchronized void act(String action) {
            if (open.get(player) != this) {
                return;
            }
            held.forget();
            switch (action) {
                case "call:group" -> call(CallModule.To.GROUP);
                case "call:near" -> call(CallModule.To.NEAR);
                case "return" -> say(places.backAsSurvivor(player));
                default -> {}
            }
        }

        @Override
        public synchronized void hold(boolean on) {
            held.hold(on);
        }

        @Override
        public synchronized void release() {
            if (open.get(player) == this) {
                held.release(player).ifPresent(this::sayKey);
            }
        }

        private void call(CallModule.To to) {
            String key =
                    "space.call." + calls.call(player, Optional.of(to)).name().toLowerCase(Locale.ROOT);
            sayKey(key);
            // The chat answer names commands; on the page their buttons are right there.
            if (key.equals("space.call.nobody")) {
                note = translations.text(player, "multiversaltale." + key + "_page");
            }
        }

        private void sayKey(String key) {
            say(translations.text(player, "multiversaltale." + key));
        }

        /** Chat is hidden while a page is open, so the page shows it too. */
        private void say(String text) {
            note = text;
            if (!text.isEmpty()) {
                messenger.send(player, text);
            }
        }

        @Override
        public void closed() {
            open.remove(player, this);
        }

        private synchronized void refresh() {
            boolean lost = held.lost();
            if (lost) {
                sayKey("places.hold.too_long");
            }
            // Redrawing would take the control out of the player's hand.
            if (held.holding()) {
                return;
            }
            SpaceView before = shown;
            SpaceView now = view();
            if (lost || !now.equals(before)) {
                listener.accept(new SpaceView(now.lines(), now.ways(), lost, now.note()));
            }
        }
    }
}
