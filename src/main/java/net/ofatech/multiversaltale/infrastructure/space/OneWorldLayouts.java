package net.ofatech.multiversaltale.infrastructure.space;

import java.nio.file.Path;
import net.ofatech.multiversaltale.domain.model.space.OpenSpace;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayout;
import net.ofatech.multiversaltale.domain.ports.game.SpaceLayouts;
import net.ofatech.multiversaltale.domain.ports.system.Log;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonAreaStore;

public final class OneWorldLayouts implements SpaceLayouts {

    private final Path folder;
    private final Log log;

    public OneWorldLayouts(Path folder, Log log) {
        this.folder = folder;
        this.log = log;
    }

    @Override
    public SpaceLayout lay(String world, OpenSpace space) {
        return new OneWorldLayout(world, space, new JsonAreaStore(folder, log), log);
    }
}
