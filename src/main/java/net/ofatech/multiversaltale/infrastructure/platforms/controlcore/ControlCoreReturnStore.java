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

/** ControlCore writes these to disk every few minutes and at shutdown, so a crash can lose the newest. */
public final class ControlCoreReturnStore implements ReturnStore {

    private static final String MOD = "multiversaltale";
    private static final String KEY = "return_point";
    private static final SaveFormat FORMAT = SaveFormat.version(1);

    private final SavesApi saves;
    private final PlayerDataApi data;
    private final Gson gson = new Gson();

    public ControlCoreReturnStore(SavesApi saves, PlayerDataApi data) {
        this.saves = saves;
        this.data = data;
    }

    static ReturnStore connect() {
        ControlCoreApi api = ControlCoreApi.get();
        return new ControlCoreReturnStore(api.saves(), api.playerData());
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
        return open(player).write(gson.toJson(point)).isSuccess();
    }

    /** A save that cannot be read, such as one from a newer version, is left alone. */
    @Override
    public void erase(PlayerId player) {
        if (open(player).read().isPresent()) {
            data.remove(id(player), MOD, KEY);
        }
    }

    private Save open(PlayerId player) {
        return saves.player(id(player), MOD, KEY, FORMAT);
    }

    private static net.ofatech.controlcore.domain.model.PlayerId id(PlayerId player) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
    }
}
