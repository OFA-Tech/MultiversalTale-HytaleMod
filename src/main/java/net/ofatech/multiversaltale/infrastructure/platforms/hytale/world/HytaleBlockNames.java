package net.ofatech.multiversaltale.infrastructure.platforms.hytale.world;

import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.accessor.SectionReader;
import java.util.Optional;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.ports.game.BlockNames;

public final class HytaleBlockNames implements BlockNames {

    @Override
    public Optional<String> at(Spot block) {
        World world = Universe.get().getWorld(block.world());
        if (world == null) {
            return Optional.empty();
        }
        int x = (int) block.x();
        int y = (int) block.y();
        int z = (int) block.z();
        SectionReader reader = new SectionReader(world.getChunkStore());
        var section = reader.sectionAt(x, y, z);
        if (section == null || !section.isValid()) {
            return Optional.empty();
        }
        var cursor = reader.sectionCursor();
        cursor.moveTo(x, y, z);
        return Optional.ofNullable(BlockType.getAssetMap().getAsset(cursor.block()))
                .map(BlockType::getId);
    }
}
