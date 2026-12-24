package net.ofatech.multiversaltale.infrastructure.platforms.hytale.room;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.OpenCustomUIInteraction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.List;
import java.util.Set;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.LeakyBlocks;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerBlocks;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerRules;
import org.joml.Vector3d;

/** The Air Maker in Hytale. Not seen in game. */
public final class HytaleAirMakers implements AirMakerBlocks {

    /** The name in the block's file and in saved worlds, so it never changes. */
    private static final String COMPONENT = "MultiversalTaleAirMaker";

    /** The name in the block's file. */
    private static final String PAGE = "MultiversalTale_AirMaker";

    private static final String ITEM = "MT_Air_Maker";
    private static final String MARK = "MT_Air_Way";
    private static final int MOST_MARKS = 100;

    private final JavaPlugin plugin;
    private ComponentType<ChunkStore, AirMakerBlock> type;

    public HytaleAirMakers(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void connect(AirMakerRules rules) {
        var blocks = plugin.getChunkStoreRegistry();
        type = blocks.registerComponent(AirMakerBlock.class, COMPONENT, AirMakerBlock.CODEC);
        var worlds = blocks.registerResource(AirMakerWorld.class, () -> new AirMakerWorld(new LeakyBlocks(Set.of())));
        blocks.registerSystem(new AirMakerSystems.Presence(type, worlds, rules));
        blocks.registerSystem(new AirMakerSystems.Ticking(worlds, rules));

        var guard = new AirMakerSystems.Guard(worlds, rules, ITEM);
        var entities = plugin.getEntityStoreRegistry();
        entities.registerSystem(new AirMakerSystems.Breaking(guard));
        entities.registerSystem(new AirMakerSystems.Damaging(guard));
        entities.registerSystem(new AirMakerSystems.DamagingByNobody(guard));
        entities.registerSystem(new AirMakerSystems.Placing(guard));

        OpenCustomUIInteraction.registerBlockEntityCustomPage(plugin, AirMakerPage.class, PAGE, (player, block) -> {
            var store = block.getStore();
            Cell machine = store.getResource(worlds).machines.get(block);
            return machine == null
                    ? null
                    : new AirMakerPage(
                            player,
                            rules.open(
                                    PlayerId.of(player.getUuid()),
                                    store.getExternalData().getWorld().getName(),
                                    machine));
        });
    }

    @Override
    public void save(String world, Cell machine, SavedRoom room) {
        var found = Universe.get().getWorld(world);
        var block = found == null ? null : BlockModule.getBlockEntity(found, machine.x(), machine.y(), machine.z());
        if (block == null) {
            return;
        }
        var store = block.getStore();
        AirMakerBlock saved = store.getComponent(block, type);
        if (saved != null) {
            saved.save(room);
            store.getComponent(block, BlockModule.BlockStateInfo.getComponentType())
                    .markNeedsSaving(store);
        }
    }

    @Override
    public void mark(PlayerId player, String world, List<Cell> way) {
        PlayerRef found = Universe.get().getPlayer(player.value());
        var entity = found == null ? null : found.getReference();
        if (entity == null
                || !entity.isValid()
                || !entity.getStore().getExternalData().getWorld().getName().equals(world)) {
            return;
        }
        int step = Math.ceilDiv(way.size(), MOST_MARKS);
        // From the end, so a long way still shows the hole itself.
        for (int i = way.size() - 1; i >= 0; i -= step) {
            Cell cell = way.get(i);
            ParticleUtil.spawnParticleEffect(
                    MARK,
                    new Vector3d(cell.x() + 0.5, cell.y() + 0.5, cell.z() + 0.5),
                    List.of(entity),
                    entity.getStore());
        }
    }
}
