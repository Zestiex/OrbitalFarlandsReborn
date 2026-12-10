package dev.greatsea;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

public final class FarlandsGeneration {
    private static final BlockState[] MATERIALS = {
            Blocks.AIR.defaultBlockState(),
            Blocks.STONE.defaultBlockState(),
            Blocks.DEEPSLATE.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(),
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.SAND.defaultBlockState(),
            Blocks.SANDSTONE.defaultBlockState(),
            Blocks.SNOW_BLOCK.defaultBlockState(),
            Blocks.WATER.defaultBlockState(),
            Blocks.GRAVEL.defaultBlockState(),
            Blocks.BEDROCK.defaultBlockState(),
            Blocks.STONE.defaultBlockState(),
            Blocks.DIRT.defaultBlockState(),
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.OAK_LOG.defaultBlockState(),
            Blocks.OAK_LEAVES.defaultBlockState(),
            Blocks.SANDSTONE.defaultBlockState(),
            Blocks.IRON_ORE.defaultBlockState(),
            Blocks.COAL_ORE.defaultBlockState(),
            Blocks.COPPER_ORE.defaultBlockState(),
            Blocks.GOLD_ORE.defaultBlockState(),
            Blocks.DIAMOND_ORE.defaultBlockState(),
            Blocks.REDSTONE_ORE.defaultBlockState(),
            Blocks.LAPIS_ORE.defaultBlockState(),
            Blocks.MOSS_BLOCK.defaultBlockState(),
            Blocks.CLAY.defaultBlockState(),
            Blocks.OBSIDIAN.defaultBlockState(),
            Blocks.SHORT_GRASS.defaultBlockState(),
            Blocks.SNOW.defaultBlockState(),
            Blocks.LAVA.defaultBlockState(),
            Blocks.POPPY.defaultBlockState(),
            Blocks.DANDELION.defaultBlockState(),
            Blocks.OAK_PLANKS.defaultBlockState(),
            Blocks.OAK_FENCE.defaultBlockState(),
            Blocks.RAIL.defaultBlockState().setValue(BlockStateProperties.RAIL_SHAPE, RailShape.EAST_WEST),
            Blocks.COBWEB.defaultBlockState(),
            Blocks.IRON_CHAIN.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.RAIL.defaultBlockState(),
            Blocks.MYCELIUM.defaultBlockState(),
            Blocks.PACKED_ICE.defaultBlockState()
    };

    private FarlandsGeneration() {}

    public static boolean intersects(ChunkAccess chunk) {
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        return FarlandsWorld.contains(x, z) || FarlandsWorld.contains(x + 15, z) ||
                FarlandsWorld.contains(x, z + 15) || FarlandsWorld.contains(x + 15, z + 15);
    }

    public static boolean fullyManaged(ChunkAccess chunk) {
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        return FarlandsWorld.contains(x, z) && FarlandsWorld.contains(x + 15, z) &&
                FarlandsWorld.contains(x, z + 15) && FarlandsWorld.contains(x + 15, z + 15);
    }

    public static BlockState state(long seed, int x, int y, int z) {
        return GeneratedIcePolicy.generated(rawState(seed, x, y, z), false, y);
    }

    private static BlockState rawState(long seed, int x, int y, int z) {
        if (FarlandsMargins.active(x, z)) return FarlandsMargins.state(seed, x, y, z);
        return unblendedState(seed, x, y, z);
    }

    static BlockState unblendedState(long seed, int x, int y, int z) {
        if (SpokelandsTerrain.contains(x, z)) return SpokelandsTerrain.state(seed, x, y, z);
        var stage = FarlandsTerrain.stage(x, z);
        if (stage == FarlandsTerrain.Stage.REPEATING) {
            if (FarlandsEmpire.backdrop(x, z)) return FarlandsSamples.backdropState(x, y, z);
            if (FarlandsEmpire.contains(x, y, z)) return FarlandsEmpire.state(x, y, z);
        }
        if (stage == FarlandsTerrain.Stage.ORBITALS && (FarlandsOrbitals.gap(seed, x, z) || FarlandsOrbitals.hasBlock(seed, x, y, z))) {
            return FarlandsOrbitals.state(seed, x, y, z);
        }
        if (stage == FarlandsTerrain.Stage.SPLIT && FarlandsTemple.contains(x, y, z)) return FarlandsTemple.state(x, y, z);
        int material = FarlandsTerrain.rawMaterial(seed, x, y, z);
        if (FarlandsWorld.contains(x, z) && FarlandsTerrain.nativeStage(stage)) {
            if (material == 0) return Blocks.AIR.defaultBlockState();
            if (stage == FarlandsTerrain.Stage.REPEATING && FarlandsRepeatingContents.changed(material)) {
                return FarlandsRepeatingContents.state(material, x, z);
            }
            if (FarlandsSamples.basalWater(stage) && y >= -64 && y <= -60) return Blocks.WATER.defaultBlockState();
            return FarlandsSamples.state(seed, x, y, z);
        }
        if (stage == FarlandsTerrain.Stage.FLOATING && (material == 1 || material == 2)) {
            return FarlandsFloating.state(seed, x, y, z);
        }
        BlockState state = MATERIALS[material];
        if ((material == 34 || material == 38) && Math.abs((long) z) > Math.abs((long) x)) {
            state = MATERIALS[material == 34 ? 38 : 34];
        }
        if (material == 37) {
            state = switch (Math.floorMod(y, 12)) {
                case 0, 1 -> Blocks.DYED_TERRACOTTA.red().defaultBlockState();
                case 4 -> Blocks.DYED_TERRACOTTA.white().defaultBlockState();
                case 5 -> Blocks.DYED_TERRACOTTA.yellow().defaultBlockState();
                case 8, 9 -> Blocks.DYED_TERRACOTTA.brown().defaultBlockState();
                default -> Blocks.DYED_TERRACOTTA.orange().defaultBlockState();
            };
        }
        if (material == 7 && stage != FarlandsTerrain.Stage.SPIKES) state = Blocks.GRASS_BLOCK.defaultBlockState();
        if ((material == 5 || material == 9) && FarlandsTerrain.rawMaterial(seed, x, y - 1, z) == 0) {
            return (material == 5 ? Blocks.SANDSTONE : Blocks.STONE).defaultBlockState();
        }
        return state;
    }

    public static ChunkAccess fill(ChunkAccess chunk, long seed) {
        int startX = chunk.getPos().getMinBlockX(), startZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = startX + dx, z = startZ + dz;
                if (!FarlandsWorld.contains(x, z)) continue;
                for (int y = chunk.getMinY(); y <= chunk.getMaxY(); y++) {
                    BlockState state = state(seed, x, y, z);
                    if (!state.equals(chunk.getBlockState(p.set(x, y, z)))) chunk.setBlockState(p, state, 0);
                }
            }
        }
        BridgeVillages.populate(chunk);
        if (!SpokelandsTerrain.contains(startX + 8, startZ + 8)) {
            FarlandsOrbitals.populate(chunk, seed);
            FarlandsTemple.populate(chunk);
            FarlandsRepeatingContents.populate(chunk, seed);
            FarlandsEmpire.populate(chunk);
        }
        return chunk;
    }
}
