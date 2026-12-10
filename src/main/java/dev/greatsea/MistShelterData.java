package dev.greatsea;

import com.mojang.serialization.Codec;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.LongStream;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Remember player-built stone roofs across restarts, without marking natural cave stone. */
public final class MistShelterData extends SavedData {
    public static final SavedDataType<MistShelterData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("unstableterrain", "mist_shelters"),
            MistShelterData::new,
            Codec.LONG_STREAM.fieldOf("blocks").codec().xmap(MistShelterData::decode, MistShelterData::encode),
            DataFixTypes.LEVEL);

    private final Set<Long> blocks = new HashSet<>();

    private static MistShelterData decode(LongStream stream) {
        var d = new MistShelterData();
        stream.forEach(d.blocks::add);
        return d;
    }

    private synchronized LongStream encode() {
        return LongStream.of(blocks.stream().mapToLong(Long::longValue).toArray());
    }

    public synchronized boolean contains(BlockPos p) {
        return blocks.contains(p.asLong());
    }

    private synchronized void add(BlockPos p) {
        if (blocks.add(p.asLong())) setDirty();
    }

    public static MistShelterData get(ServerLevel world) {
        return world.getDataStorage().computeIfAbsent(TYPE);
    }

    public static void placed(ServerLevel world, BlockPos pos) {
        if (MistRegion.active(world) && MistRegion.contains(pos.getX(), pos.getZ())) {
            get(world).add(pos);
        }
    }
}
