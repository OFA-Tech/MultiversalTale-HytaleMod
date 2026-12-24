package net.ofatech.multiversaltale.application.room;

import com.google.auto.service.AutoService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.application.component.FeatureModule;
import net.ofatech.multiversaltale.application.component.ModuleContext;
import net.ofatech.multiversaltale.domain.event.PlayerLeft;
import net.ofatech.multiversaltale.domain.event.RoomEmptied;
import net.ofatech.multiversaltale.domain.event.RoomFilled;
import net.ofatech.multiversaltale.domain.event.RoomOpened;
import net.ofatech.multiversaltale.domain.event.Subscription;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.AirMakerView;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.RoomChange;
import net.ofatech.multiversaltale.domain.model.room.RoomState;
import net.ofatech.multiversaltale.domain.model.room.RoomStatus;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import net.ofatech.multiversaltale.domain.ports.config.PlaceSettings;
import net.ofatech.multiversaltale.domain.ports.event.EventPublisher;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerBlocks;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerRules;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerScreen;
import net.ofatech.multiversaltale.domain.ports.game.AirServices;
import net.ofatech.multiversaltale.domain.ports.game.Bodies;
import net.ofatech.multiversaltale.domain.ports.game.LivingBody;
import net.ofatech.multiversaltale.domain.ports.game.Translations;
import net.ofatech.multiversaltale.domain.result.Error;
import net.ofatech.multiversaltale.domain.result.Result;

/** Connects the blocks of Air Makers and their page to the rooms. */
@AutoService(FeatureModule.class)
public final class AirMakerModule implements FeatureModule, AirMakerRules {

    private static final int MARK_SECONDS = 10;

    /** How many blocks the marks go on upwards where the air gets out to the sky. */
    private static final int MARKS_UP = 6;

    private static final int MINUTE = 60;

    private final AirMakers makers;
    private final Rooms rooms;
    private final Translations translations;
    private final Bodies bodies;
    private final AirMakerBlocks blocks;
    private final BlockRules blockRules;
    private final EventPublisher events;

    private final Map<PlayerId, Screen> open = new ConcurrentHashMap<>();
    private final Map<PlayerId, Marks> marks = new ConcurrentHashMap<>();
    private Subscription leaving = () -> {};

    public AirMakerModule(
            AirMakers makers,
            Rooms rooms,
            Translations translations,
            Bodies bodies,
            AirMakerBlocks blocks,
            BlockRules blockRules,
            EventPublisher events) {
        this.makers = makers;
        this.rooms = rooms;
        this.translations = translations;
        this.bodies = bodies;
        this.blocks = blocks;
        this.blockRules = blockRules;
        this.events = events;
    }

    @Override
    public void setup(ModuleContext context) {
        blocks.connect(this);
        bodies.everySecond(this::turn);
        rooms.onChange(change -> {
            if (!change.gone()) {
                blocks.save(change.world(), change.machine(), change.saved());
            }
            tell(change);
        });
        leaving = context.events().subscribe(PlayerLeft.class, event -> {
            open.remove(event.player().id());
            marks.remove(event.player().id());
        });
    }

    @Override
    public void start(ModuleContext context) {
        context.capabilities().find(AirServices.class).ifPresent(others -> {
            rooms.askOthers(others);
            context.capabilities().find(PlaceSettings.class).ifPresent(settings -> blockRules.start(settings, others));
        });
    }

    @Override
    public void shutdown() {
        leaving.close();
        open.clear();
        marks.clear();
    }

    @Override
    public Optional<String> whyNotPlace(PlayerId player) {
        return refusal(Optional.of(player), makers.mayPlace(player));
    }

    @Override
    public Optional<String> whyNotBreak(String world, Cell machine, Optional<PlayerId> player) {
        return refusal(player, makers.mayBreak(world, machine, player));
    }

    @Override
    public void placed(String world, Cell machine, Optional<PlayerId> owner, boolean runByMod) {
        makers.placed(world, machine, owner, runByMod);
    }

    @Override
    public void load(String world, Cell machine, Optional<PlayerId> owner, SavedRoom saved, boolean runByMod) {
        makers.load(world, machine, owner, saved, runByMod);
    }

    @Override
    public void unload(String world, Cell machine) {
        makers.unload(world, machine);
    }

    @Override
    public void broken(String world, Cell machine) {
        makers.broken(world, machine);
    }

    @Override
    public void tick(String world, AirBlocks land) {
        blockRules.askOthers();
        rooms.tick(world, land);
    }

    @Override
    public Tightness tightness(String block, String base) {
        return blockRules.of(block, base);
    }

    @Override
    public int tightnessVersion() {
        return blockRules.version();
    }

    @Override
    public boolean tightnessAsked() {
        return blockRules.askedAll();
    }

    @Override
    public void closed(String world) {
        makers.closed(world);
    }

    @Override
    public AirMakerScreen open(PlayerId player, String world, Cell machine) {
        Screen screen = new Screen(player, world, machine);
        open.put(player, screen);
        return screen;
    }

    private void tell(RoomChange change) {
        boolean hasAir = change.saved().air();
        if (hasAir && !change.hadAir()) {
            events.publish(new RoomFilled(change.world(), change.machine()));
        }
        if (change.now() == RoomState.LEAKING && change.before() != RoomState.LEAKING) {
            events.publish(new RoomOpened(change.world(), change.machine()));
        }
        if (!hasAir && change.hadAir()) {
            events.publish(new RoomEmptied(change.world(), change.machine()));
        }
    }

    private void turn(LivingBody body) {
        PlayerId player = body.player();
        String world = body.head().world();
        Marks shown = marks.get(player);
        if (shown != null) {
            boolean goOn = shown.left() > 0 && mark(player, world, shown.machine());
            if (goOn) {
                marks.put(player, new Marks(shown.machine(), shown.left() - 1));
            } else {
                marks.remove(player);
            }
        }
        Screen screen = open.get(player);
        if (screen != null) {
            screen.refresh(world);
        }
    }

    /** @return whether there is a hole to lead to */
    private boolean mark(PlayerId player, String world, Cell machine) {
        List<Cell> way = way(world, machine);
        if (!way.isEmpty()) {
            blocks.mark(player, world, way);
        }
        return !way.isEmpty();
    }

    private List<Cell> way(String world, Cell machine) {
        Optional<RoomStatus> status = rooms.status(world, machine).filter(AirMakerModule::hasWay);
        if (status.isEmpty()) {
            return List.of();
        }
        List<Cell> way = new ArrayList<>(status.get().way());
        if (status.get().toSky()) {
            Cell last = way.getLast();
            for (int up = 1; up <= MARKS_UP; up++) {
                way.add(new Cell(last.x(), last.y() + up, last.z()));
            }
        }
        return way;
    }

    private static boolean hasWay(RoomStatus status) {
        return switch (status.state()) {
            case OPEN, TOO_BIG, LEAKING -> !status.way().isEmpty();
            default -> false;
        };
    }

    private Optional<String> refusal(Optional<PlayerId> player, Result<Void> answer) {
        return answer.isSuccess()
                ? Optional.empty()
                : Optional.of(player.map(who -> refusal(who, answer.error()))
                        .orElse(answer.error().description()));
    }

    private String refusal(PlayerId player, Error error) {
        return text(player, error.code().toLowerCase(Locale.ROOT)).replace("{n}", String.valueOf(AirMakers.MOST_EACH));
    }

    private String text(PlayerId player, String key) {
        return translations.text(player, "multiversaltale." + key);
    }

    private String state(PlayerId player, RoomStatus status) {
        int left = status.secondsLeft();
        return text(player, "room.state." + stateKey(status))
                .replace("{n}", String.valueOf(minutes(status) ? left / MINUTE : left))
                .replace("{size}", String.valueOf(status.limit()))
                .replace("{reach}", String.valueOf(status.reach()));
    }

    private static String stateKey(RoomStatus status) {
        String key = status.state().name().toLowerCase(Locale.ROOT);
        if (status.state() != RoomState.SWITCHED_OFF) {
            return key;
        }
        if (status.kept()) {
            return key + ".kept";
        }
        if (status.secondsLeft() == 0) {
            return key;
        }
        return key + (minutes(status) ? ".minutes" : ".seconds");
    }

    private static boolean minutes(RoomStatus status) {
        return status.state() == RoomState.SWITCHED_OFF && status.secondsLeft() >= 2 * MINUTE;
    }

    private record Marks(Cell machine, int left) {}

    private final class Screen implements AirMakerScreen {

        private final PlayerId player;
        private final String world;
        private final Cell machine;
        private volatile String note = "";
        private volatile boolean elsewhere;
        private volatile AirMakerView shown;
        private volatile Consumer<AirMakerView> listener = view -> {};

        private Screen(PlayerId player, String world, Cell machine) {
            this.player = player;
            this.world = world;
            this.machine = machine;
        }

        @Override
        public AirMakerView view() {
            AirMakerView now = rooms.status(world, machine)
                    .filter(status -> !elsewhere)
                    .map(this::draw)
                    .orElseGet(() -> new AirMakerView("", "", false, "", false, false, "", true));
            shown = now;
            return now;
        }

        @Override
        public void switchTo(boolean on) {
            note = refusal(Optional.of(player), makers.switchTo(player, world, machine, on))
                    .orElse("");
        }

        @Override
        public void showWay() {
            if (!mark(player, world, machine)) {
                note = text(player, "room.no_way");
                return;
            }
            marks.put(player, new Marks(machine, MARK_SECONDS - 1));
            Cell end = rooms.status(world, machine).orElseThrow().way().getLast();
            note = text(player, "room.way")
                    .replace("{x}", String.valueOf(end.x()))
                    .replace("{y}", String.valueOf(end.y()))
                    .replace("{z}", String.valueOf(end.z()));
        }

        @Override
        public void onChange(Consumer<AirMakerView> newListener) {
            listener = newListener;
        }

        @Override
        public void closed() {
            open.remove(player, this);
        }

        private void refresh(String playerWorld) {
            elsewhere = !playerWorld.equals(world);
            AirMakerView before = shown;
            AirMakerView now = view();
            if (!now.equals(before)) {
                listener.accept(now);
            }
        }

        private AirMakerView draw(RoomStatus status) {
            return new AirMakerView(
                    state(player, status),
                    status.size() == 0
                            ? ""
                            : text(player, "room.size")
                                    .replace("{n}", String.valueOf(status.size()))
                                    .replace("{limit}", String.valueOf(status.limit())),
                    status.on(),
                    text(player, status.on() ? "room.switch_off" : "room.switch_on"),
                    makers.mayUse(player, world, machine),
                    hasWay(status),
                    note,
                    false);
        }
    }
}
