package dev.greatsea;

import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Generation/placement sanitization and removal of saved ominous vaults on load. */
public final class ForbiddenWorldBlocks {
    public static final AtomicLong ancientReplacements = new AtomicLong();

    private ForbiddenWorldBlocks() {}

    public static boolean ominousVault(BlockState state) {
        return state.is(Blocks.VAULT) && state.getValue(VaultBlock.OMINOUS);
    }

    public static boolean allowsOminous(ServerLevel world, int x, int z) {
        return world.dimension().equals(Level.OVERWORLD) && allowsOminous(x, z);
    }

    public static boolean allowsOminous(int x, int z) {
        return FarlandsWorld.contains(x, z) && !SpokelandsTerrain.contains(x, z) &&
                FarlandsWorld.depth(x, z) >= FarlandsTerrain.start(FarlandsTerrain.Stage.CORRUPTED);
    }

    public static BlockState generated(ServerLevel world, BlockPos pos, BlockState state) {
        if (MistRegion.active(world) && MistRegion.frost(world.getSeed(), pos.getX(), pos.getZ())) {
            state = MistTerrain.frozen(state);
        }
        if (GeneratedIcePolicy.isIce(state) && !(MistRegion.active(world) && MistRegion.contains(pos.getX(), pos.getZ()))) {
            return GeneratedIcePolicy.generated(state, false, pos.getY());
        }
        if (state.is(Blocks.ANCIENT_DEBRIS)) {
            ancientReplacements.incrementAndGet();
            return Blocks.AIR.defaultBlockState();
        }
        return ominousVault(state) && !allowsOminous(world, pos.getX(), pos.getZ()) ? Blocks.AIR.defaultBlockState() : state;
    }

    public static void removeSavedVaults(ServerLevel world, LevelChunk chunk) {
        clean(world, chunk, false);
    }

    public static void removeGenerated(ServerLevel world, LevelChunk chunk) {
        clean(world, chunk, true);
        GeneratedIcePolicy.cleanGenerated(world, chunk);
    }

    private static void clean(ServerLevel world, LevelChunk chunk, boolean generated) {
        if (!UnstableMobSpawns.supported(world)) return;
        var sections = chunk.getSections();
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (!section.maybeHas(s -> ominousVault(s) || generated && s.is(Blocks.ANCIENT_DEBRIS))) continue;
            int bottom = chunk.getMinY() + i * 16;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState cur = section.getBlockState(x, y, z);
                        if (ominousVault(cur) && !allowsOminous(world, chunk.getPos().getMinBlockX() + x, chunk.getPos().getMinBlockZ() + z)
                                || generated && cur.is(Blocks.ANCIENT_DEBRIS)) {
                            pos.set(chunk.getPos().getMinBlockX() + x, bottom + y, chunk.getPos().getMinBlockZ() + z);
                            if (generated) chunk.setBlockState(pos, Blocks.AIR.defaultBlockState(), 3);
                            else world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }
    }
}
