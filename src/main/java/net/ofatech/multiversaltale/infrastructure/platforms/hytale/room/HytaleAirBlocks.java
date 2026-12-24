package net.ofatech.multiversaltale.infrastructure.platforms.hytale.room;

import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.protocol.BlockMaterial;
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.HeightmapColumn;
import com.hypixel.hytale.server.core.universe.world.chunk.heightmap.TreeHeightmap;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.ofatech.multiversaltale.domain.model.room.Area;
import net.ofatech.multiversaltale.domain.model.room.BlockShape;
import net.ofatech.multiversaltale.domain.model.room.Box;
import net.ofatech.multiversaltale.domain.model.room.Cell;
import net.ofatech.multiversaltale.domain.model.room.Tightness;
import net.ofatech.multiversaltale.domain.ports.game.AirBlocks;
import net.ofatech.multiversaltale.domain.ports.game.AirMakerRules;

/** Reads one world. Only for the thread of that world. Not seen in game. */
final class HytaleAirBlocks implements AirBlocks {

    private final ChunkStore chunks;
    private final AirMakerRules rules;

    /** shortcut: a block file edited while the server runs keeps its old shape until the world opens again. */
    private final Map<Part, BlockShape> shapes = new HashMap<>();

    private int version;

    HytaleAirBlocks(ChunkStore chunks, AirMakerRules rules) {
        this.chunks = chunks;
        this.rules = rules;
    }

    @Override
    public int rules() {
        return rules.tightnessAsked() ? rules.tightnessVersion() : NOT_ASKED;
    }

    /**
     * Hytale's counter is a short that wraps, so as it is it could look like {@link #NOT_LOADED}. The version of the rules above
     * it makes every room search again when a rule changes.
     */
    @Override
    public int changes(Area area) {
        BlockSection section = section(area);
        if (section == null) {
            return NOT_LOADED;
        }
        int now = rules.tightnessVersion();
        if (now != version) {
            version = now;
            shapes.clear();
        }
        return (now & Short.MAX_VALUE) << Short.SIZE | Short.toUnsignedInt(section.getLocalChangeCounter());
    }

    @Override
    public BlockShape shape(Cell cell) {
        BlockSection section = section(cell.area());
        int block = section.get(cell.x(), cell.y(), cell.z());
        if (block == BlockType.EMPTY_ID) {
            return BlockShape.EMPTY;
        }
        return shapes.computeIfAbsent(
                new Part(
                        block,
                        section.getRotationIndex(cell.x(), cell.y(), cell.z()),
                        section.getFiller(cell.x(), cell.y(), cell.z())),
                this::shape);
    }

    /** The older kind of height map looks through glass, so with it the search goes on to its limit instead. */
    @Override
    public boolean openToSky(Cell cell) {
        var reference = chunks.getChunkReference(ChunkUtil.indexChunkFromBlock(cell.x(), cell.z()));
        var column = reference == null || !reference.isValid()
                ? null
                : chunks.getStore().getComponent(reference, HeightmapColumn.getComponentType());
        return column != null
                && column.getHeightmap() instanceof TreeHeightmap
                && column.getCollisionHeight(cell.x(), cell.z()) <= cell.y();
    }

    private BlockSection section(Area area) {
        var reference = chunks.getChunkSectionReference(area.x(), area.y(), area.z());
        return reference == null || !reference.isValid()
                ? null
                : chunks.getStore().getComponent(reference, BlockSection.getComponentType());
    }

    private BlockShape shape(Part part) {
        BlockType block = BlockType.getAssetMap().getAsset(part.block());
        if (block == null) {
            return BlockShape.EMPTY;
        }
        Tightness tightness = rules.tightness(block.getId(), base(block));
        if (tightness == Tightness.YES) {
            return BlockShape.FULL;
        }
        if (tightness == Tightness.NO || block.getMaterial() == BlockMaterial.Empty) {
            return BlockShape.EMPTY;
        }
        BlockBoundingBoxes boxes = BlockBoundingBoxes.getAssetMap().getAsset(block.getHitboxTypeIndex());
        if (boxes == null) {
            return BlockShape.FULL;
        }
        int x = FillerBlockUtil.unpackX(part.filler());
        int y = FillerBlockUtil.unpackY(part.filler());
        int z = FillerBlockUtil.unpackZ(part.filler());
        return BlockShape.of(Arrays.stream(boxes.get(part.rotation()).getDetailBoxes())
                .map(box -> new Box(box.min.x, box.min.y, box.min.z, box.max.x, box.max.y, box.max.z).from(x, y, z))
                .toList());
    }

    /** An open gate is a block of its own in Hytale, which knows the gate it belongs to. */
    private static String base(BlockType block) {
        BlockType base = block;
        for (String key = base.getDefaultStateKey(); key != null; key = base.getDefaultStateKey()) {
            BlockType next = BlockType.getAssetMap().getAsset(key);
            if (next == null || next == base) {
                return key;
            }
            base = next;
        }
        return base.getId();
    }

    /** @param filler which part of a block larger than one position this is, as Hytale packs it */
    private record Part(int block, int rotation, int filler) {}
}
