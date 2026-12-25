package net.ofatech.multiversaltale.infrastructure.platforms.hytale;

import com.hypixel.hytale.protocol.UpdateType;
import com.hypixel.hytale.protocol.packets.assets.UpdateWeathers;
import com.hypixel.hytale.server.core.asset.type.weather.config.Weather;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.sky.MoonPhase;
import net.ofatech.multiversaltale.domain.ports.game.MoonPictures;

/**
 * Sends one player copies of the weathers with other moons; the server's own weathers stay as they are. Changed are the
 * weathers with Hytale's normal five moons, and ours whose five are all full (the red moon). Any other keeps its own.
 */
final class HytaleMoonPictures implements MoonPictures {

    private static final String FOLDER = "Sky/MoonCycle/";
    private static final List<String> NORMAL = List.of(
            FOLDER + "Moon_Full.png",
            FOLDER + "Moon_Gibbous.png",
            FOLDER + "Moon_Half.png",
            FOLDER + "Moon_Crescent.png",
            FOLDER + "Moon_New.png");
    private static final List<String> ALL_FULL = java.util.Collections.nCopies(NORMAL.size(), FOLDER + "Moon_Full.png");

    @Override
    public void show(PlayerId player, Map<Integer, MoonPhase> bySlot) {
        send(player, bySlot);
    }

    @Override
    public void restore(PlayerId player) {
        send(player, Map.of());
    }

    /** An empty map sends the weathers as they are. */
    private void send(PlayerId player, Map<Integer, MoonPhase> bySlot) {
        PlayerRef target = Universe.get().getPlayer(player.value());
        if (target == null) {
            return;
        }
        var assets = Weather.getAssetMap();
        Map<Integer, com.hypixel.hytale.protocol.Weather> changed = new HashMap<>();
        for (var entry : assets.getAssetMap().entrySet()) {
            com.hypixel.hytale.protocol.Weather packet = entry.getValue().toPacket();
            if (packet.moons == null || packet.moons.size() != NORMAL.size()) {
                continue;
            }
            List<String> own = packet.moons.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .map(Map.Entry::getValue)
                    .toList();
            boolean normal = own.equals(NORMAL);
            if (!normal && !(entry.getKey().startsWith("MT_") && own.equals(ALL_FULL))) {
                continue;
            }
            com.hypixel.hytale.protocol.Weather copy = packet.clone();
            if (!bySlot.isEmpty()) {
                Map<Integer, String> moons = new HashMap<>();
                int slot = 0;
                for (Integer day : packet.moons.keySet().stream().sorted().toList()) {
                    // The red moon stays full whatever the night.
                    moons.put(day, ours(normal ? bySlot.get(slot) : MoonPhase.FULL));
                    slot++;
                }
                copy.moons = moons;
            }
            changed.put(assets.getIndex(entry.getKey()), copy);
        }
        if (changed.isEmpty()) {
            if (bySlot.isEmpty()) {
                return;
            }
            throw new IllegalStateException("No weather has Hytale's five moon pictures: the pictures do not match");
        }
        target.getPacketHandler().write(new UpdateWeathers(UpdateType.AddOrUpdate, changed));
    }

    private static String ours(MoonPhase phase) {
        StringBuilder name = new StringBuilder(FOLDER + "MT_Moon");
        for (String word : phase.name().split("_")) {
            name.append('_').append(word.charAt(0)).append(word.substring(1).toLowerCase(java.util.Locale.ROOT));
        }
        return name.append(".png").toString();
    }
}
