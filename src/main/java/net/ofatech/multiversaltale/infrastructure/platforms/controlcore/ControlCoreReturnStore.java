package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.Optional;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.PlayerDataApi;
import net.ofatech.controlcore.api.Save;
import net.ofatech.controlcore.api.SaveFormat;
import net.ofatech.controlcore.api.SavesApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.place.ReturnStore;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** Saving and erasing reach the disk at once: after a crash, an old point would move a player who is already home. */
public final class ControlCoreReturnStore implements ReturnStore {

    private static final String MOD = "multiversaltale";
    private static final String KEY = "return_point";
    private static final SaveFormat FORMAT = SaveFormat.version(1);

    private final SavesApi saves;
    private final PlayerDataApi data;
    private final Log log;
    private final Gson gson = new Gson();

    public ControlCoreReturnStore(SavesApi saves, PlayerDataApi data, Log log) {
        this.saves = saves;
        this.data = data;
        this.log = log;
    }

    static ReturnStore connect(Log log) {
        ControlCoreApi api = ControlCoreApi.get();
        return new ControlCoreReturnStore(api.saves(), api.playerData(), log);
    }

    @Override
    public Optional<Spot> find(PlayerId player) {
        try {
            return open(player)
                    .read()
                    .map(json -> gson.fromJson(json, Spot.class))
                    .filter(point -> point.world() != null);
        } catch (JsonParseException e) {
            return Optional.empty();
        }
    }

    @Override
    public boolean save(PlayerId player, Spot point) {
        Save save = open(player);
        return save.write(gson.toJson(point)).isSuccess() && save.flush().isSuccess();
    }

    /** A save that cannot be read, such as one from a newer version, is left alone. */
    @Override
    public void erase(PlayerId player) {
        Save save = open(player);
        if (save.read().isEmpty()) {
            return;
        }
        data.remove(id(player), MOD, KEY);
        if (!save.flush().isSuccess()) {
            log.warn("The return point of " + player.value()
                    + " is erased but not on disk yet. A crash before the next write would bring it back.");
        }
    }

    private Save open(PlayerId player) {
        return saves.player(id(player), MOD, KEY, FORMAT);
    }

    private static net.ofatech.controlcore.domain.model.PlayerId id(PlayerId player) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
    }
}
