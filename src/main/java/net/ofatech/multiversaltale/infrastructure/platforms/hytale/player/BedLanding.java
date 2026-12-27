package net.ofatech.multiversaltale.infrastructure.platforms.hytale.player;

import com.hypixel.hytale.server.core.entity.entities.player.data.PlayerRespawnPointData;
import net.ofatech.multiversaltale.domain.model.place.Spot;
import net.ofatech.multiversaltale.domain.model.room.Cell;

record BedLanding(Spot saved, Cell block) {

    private static final double TOLERANCE = 0.01;

    static boolean matchesAny(Spot chosen, PlayerRespawnPointData[] points) {
        if (points == null) {
            return false;
        }
        for (var point : points) {
            var at = point.getRespawnPosition();
            var block = point.getBlockPosition();
            if (new BedLanding(
                            new Spot(chosen.world(), at.x(), at.y(), at.z()), new Cell(block.x(), block.y(), block.z()))
                    .matches(chosen)) {
                return true;
            }
        }
        return false;
    }

    boolean matches(Spot chosen) {
        if (!saved.world().equals(chosen.world())) {
            return false;
        }
        if (near(chosen.x(), saved.x()) && near(chosen.y(), saved.y()) && near(chosen.z(), saved.z())) {
            return true;
        }
        if (!near(chosen.y(), block.y())) {
            return false;
        }
        double centreX = block.x() + 0.5;
        double centreZ = block.z() + 0.5;
        long dx = Math.round(chosen.x() - centreX);
        long dz = Math.round(chosen.z() - centreZ);
        return dx >= -2
                && dx <= 2
                && dz >= -2
                && dz <= 2
                && (dx != 0 || dz != 0)
                && near(chosen.x(), centreX + dx)
                && near(chosen.z(), centreZ + dz);
    }

    private static boolean near(double actual, double chosen) {
        return actual >= chosen - TOLERANCE && actual <= chosen + TOLERANCE;
    }
}
