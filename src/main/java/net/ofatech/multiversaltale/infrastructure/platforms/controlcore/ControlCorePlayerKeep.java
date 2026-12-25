package net.ofatech.multiversaltale.infrastructure.platforms.controlcore;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.PlayerDataApi;
import net.ofatech.controlcore.api.Save;
import net.ofatech.controlcore.api.SaveFormat;
import net.ofatech.controlcore.api.SavesApi;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.ports.place.PlayerKeep;
import net.ofatech.multiversaltale.domain.ports.system.Log;

/** ControlCore moves a damaged save aside itself; numbers we cannot understand inside a sound one are moved here. */
public final class ControlCorePlayerKeep implements PlayerKeep {

    private static final String MOD = "multiversaltale";
    private static final SaveFormat FORMAT = SaveFormat.version(1);
    private static final TypeToken<Map<String, Double>> NUMBERS = new TypeToken<>() {};

    private final SavesApi saves;
    private final PlayerDataApi data;
    private final Log log;
    private final Gson gson = new Gson();
    /** One save written since the last flush: flushing it writes ControlCore's whole player file. */
    private volatile Save unflushed;

    public ControlCorePlayerKeep(SavesApi saves, PlayerDataApi data, Log log) {
        this.saves = saves;
        this.data = data;
        this.log = log;
    }

    static PlayerKeep connect(Log log) {
        ControlCoreApi api = ControlCoreApi.get();
        return new ControlCorePlayerKeep(api.saves(), api.playerData(), log);
    }

    @Override
    public Map<String, Double> read(PlayerId player, String key) {
        Optional<String> json = open(player, key).read();
        if (json.isEmpty()) {
            return Map.of();
        }
        try {
            Map<String, Double> found = gson.fromJson(json.get(), NUMBERS);
            if (found != null && found.values().stream().allMatch(Objects::nonNull)) {
                return finite(found);
            }
        } catch (JsonParseException | NumberFormatException e) {
            // Moved aside below.
        }
        setAside(player, key, json.get());
        return Map.of();
    }

    @Override
    public void write(PlayerId player, String key, Map<String, Double> numbers) {
        Save save = open(player, key);
        Map<String, Double> finite = finite(numbers);
        if (!finite.isEmpty()) {
            // A refused write is logged by ControlCore, and shown on its Health page.
            if (save.write(gson.toJson(finite)).isSuccess()) {
                unflushed = save;
            }
        } else if (save.read().isPresent()) {
            data.remove(id(player), MOD, key);
            unflushed = save;
        }
    }

    @Override
    public void flush() {
        Save save = unflushed;
        if (save != null) {
            unflushed = null;
            save.flush();
        }
    }

    private static Map<String, Double> finite(Map<String, Double> numbers) {
        Map<String, Double> found = new HashMap<>(numbers);
        found.values().removeIf(number -> !Double.isFinite(number));
        return found;
    }

    private void setAside(PlayerId player, String key, String content) {
        var id = id(player);
        String aside = key + "_damaged";
        for (int next = 2; data.get(id, MOD, aside).isPresent(); next++) {
            aside = key + "_damaged_" + next;
        }
        data.put(id, MOD, aside, content);
        data.remove(id, MOD, key);
        log.warn("The saved " + key + " of " + player.value() + " cannot be read. It was kept as " + aside
                + " and starts empty.");
    }

    private Save open(PlayerId player, String key) {
        return saves.player(id(player), MOD, key, FORMAT);
    }

    private static net.ofatech.controlcore.domain.model.PlayerId id(PlayerId player) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(player.value());
    }
}
