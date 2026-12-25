package net.ofatech.multiversaltale.fakes;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.game.SkyWorlds;

public final class FakeSkyWorlds implements SkyWorlds {

    public final Map<String, String> forced = new HashMap<>();
    public final Map<String, String> configured = new HashMap<>();
    public final Map<String, Collection<PlayerId>> players = new HashMap<>();
    private final Set<String> known;
    private final String main;
    public int forces;

    public FakeSkyWorlds() {
        this("default");
    }

    public FakeSkyWorlds(String main, String... weathers) {
        this.main = main;
        this.known = Set.of(weathers);
    }

    @Override
    public Optional<String> main() {
        return Optional.of(main);
    }

    @Override
    public long seed() {
        return 7;
    }

    @Override
    public Collection<PlayerId> players(String world) {
        return players.getOrDefault(world, List.of());
    }

    @Override
    public void weather(String world, Consumer<Weather> work) {
        work.accept(new Weather() {
            @Override
            public Optional<String> forced() {
                return Optional.ofNullable(forced.get(world));
            }

            @Override
            public Optional<String> configured() {
                return Optional.ofNullable(configured.get(world));
            }

            @Override
            public boolean exists(String id) {
                return known.contains(id);
            }

            @Override
            public void force(Optional<String> id) {
                forces++;
                id.ifPresentOrElse(value -> forced.put(world, value), () -> forced.remove(world));
            }
        });
    }
}
