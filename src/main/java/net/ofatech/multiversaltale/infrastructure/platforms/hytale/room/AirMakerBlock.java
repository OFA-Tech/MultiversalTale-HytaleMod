package net.ofatech.multiversaltale.infrastructure.platforms.hytale.room;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.multiversaltale.domain.model.PlayerId;
import net.ofatech.multiversaltale.domain.model.room.SavedRoom;

/** Marks a Hytale block as an Air Maker and holds what it saves. */
public final class AirMakerBlock implements Component<ChunkStore> {

    static final BuilderCodec<AirMakerBlock> CODEC = BuilderCodec.builder(AirMakerBlock.class, AirMakerBlock::new)
            .append(new KeyedCodec<>("Owner", Codec.UUID_STRING), (b, v) -> b.owner = v, b -> b.owner)
            .add()
            .append(new KeyedCodec<>("On", Codec.BOOLEAN), (b, v) -> b.on = v, b -> b.on)
            .add()
            .append(new KeyedCodec<>("Air", Codec.BOOLEAN), (b, v) -> b.air = v, b -> b.air)
            .add()
            .append(new KeyedCodec<>("AirEnds", Codec.INSTANT), (b, v) -> b.airEnds = v, b -> b.airEnds)
            .add()
            .append(new KeyedCodec<>("RunByMod", Codec.BOOLEAN), (b, v) -> b.runByMod = v, b -> b.runByMod)
            .add()
            .build();

    private UUID owner;
    private boolean on = SavedRoom.NEW.on();
    private boolean air;
    private Instant airEnds;

    /** Set in the block's file. */
    private boolean runByMod;

    Optional<PlayerId> owner() {
        return Optional.ofNullable(owner).map(PlayerId::of);
    }

    boolean runByMod() {
        return runByMod;
    }

    SavedRoom room() {
        return new SavedRoom(on, air, Optional.ofNullable(airEnds));
    }

    void own(Optional<PlayerId> player) {
        owner = player.map(PlayerId::value).orElse(null);
    }

    void save(SavedRoom room) {
        on = room.on();
        air = room.air();
        airEnds = room.airEnds().orElse(null);
    }

    @Override
    public Component<ChunkStore> clone() {
        AirMakerBlock copy = new AirMakerBlock();
        copy.owner = owner;
        copy.on = on;
        copy.air = air;
        copy.airEnds = airEnds;
        copy.runByMod = runByMod;
        return copy;
    }
}
