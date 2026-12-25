package net.ofatech.multiversaltale.fakes;

import java.nio.file.Path;
import java.util.List;
import net.ofatech.multiversaltale.application.place.Dangers;
import net.ofatech.multiversaltale.application.place.Places;
import net.ofatech.multiversaltale.application.place.Zones;
import net.ofatech.multiversaltale.domain.model.place.PlaceCatalog;
import net.ofatech.multiversaltale.infrastructure.persistence.JsonSkyFiles;

/** For tests that need a module with zones, but none in it. */
public final class NoZones {

    private NoZones() {}

    public static Zones make() {
        RecordingLog log = new RecordingLog();
        return new Zones(
                log,
                new FakeClock(),
                new JsonSkyFiles(Path.of("build", "no-zones"), log),
                Places.withoutOwners(() -> new PlaceCatalog(List.of(), List.of())),
                new Dangers(log),
                (player, key) -> key,
                new FakeMessenger(),
                new FakeSkyWorlds());
    }
}
