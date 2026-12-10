package dev.greatsea;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

public final class SeaDecoration {
    private record Voxel(int x, int y, int z, BlockState state) {}

    private record Palm(List<Voxel> blocks, List<Voxel> roots) {}

    private static final class PalmTemplates {
        private static final List<Palm> PALMS = loadPalms();
    }

    /** Compatibility hooks for the former coral pass; the restored plant pass writes its own chunk. */
    public static boolean inOceanVegetationPass() {
        return false;
    }

    public static boolean permitsOceanVegetation(WorldGenLevel world, BlockPos pos, BlockState state) {
        return false;
    }

    private SeaDecoration() {}

    public static void decorate(ChunkAccess chunk, WorldGenLevel world) {
        long seed = world.getSeed();
        SeaConfig c = GreatSea.CONFIG;
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = sx + dx, z = sz + dz;
                if (!SeaTerrain.contains(c, x, z)) continue;
                int top = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, dx, dz);
                long h = SeaTerrain.hash(seed + 93, x, z);
                BlockState bed = chunk.getBlockState(pos.set(x, top, z));
                double density = vegetationDensity(c, seed, x, z, top);
                if (density > 0 && (bed.is(Blocks.SAND) || bed.is(Blocks.GRAVEL))) {
                    var biome = chunk.getNoiseBiome(x >> 2, 0, z >> 2);
                    boolean cold = biome.is(Biomes.COLD_OCEAN) || biome.is(Biomes.DEEP_COLD_OCEAN) ||
                            biome.is(Biomes.FROZEN_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN);
                    double patch = .55 + .45 * (SeaTerrain.noise(seed + 94, x, z, 32) + 1) * .5;
                    double kelpChance = (cold ? .045 : .026) * density * patch;
                    double grassChance = (cold ? .19 : .23) * density * patch;
                    if (SeaTerrain.unit(h) < kelpChance) {
                        int length = kelpLength(c, cold, h);
                        length = Math.min(length, c.seaLevel - top - 3);
                        int free = 0;
                        while (free < length && sourceWater(chunk.getBlockState(pos.set(x, top + free + 1, z)))) free++;
                        length = free;
                        for (int dy = 1; dy <= length; dy++) {
                            chunk.setBlockState(pos.set(x, top + dy, z),
                                    dy == length ? Blocks.KELP.defaultBlockState().setValue(KelpBlock.AGE, 25)
                                            : Blocks.KELP_PLANT.defaultBlockState(), 0);
                        }
                    } else if (SeaTerrain.unit(h) < kelpChance + grassChance &&
                            sourceWater(chunk.getBlockState(pos.set(x, top + 1, z)))) {
                        chunk.setBlockState(pos, Blocks.SEAGRASS.defaultBlockState(), 0);
                    }
                }
            }
        }
        grid(chunk, seed + 201, c.deadBushSpacing, 0, (x, z, h) -> {
            if (x < sx || x >= sx + 16 || z < sz || z >= sz + 16) return;
            int top = landHeight(chunk, seed, x, z);
            if (top == Integer.MIN_VALUE || SeaTerrain.unit(h) > c.deadBushChance) return;
            if (chunk.getBlockState(pos.set(x, top, z)).is(Blocks.SAND) &&
                    chunk.getBlockState(pos.set(x, top + 1, z)).isAir()) {
                chunk.setBlockState(pos.set(x, top + 1, z), Blocks.DEAD_BUSH.defaultBlockState(), 0);
            }
        });
        for (var candidate : PalmLayout.candidates(seed, sx - 12, sz - 12, sx + 27, sz + 27, c.palmSpacing)) {
            int x = candidate.x(), z = candidate.z();
            long h = candidate.hash();
            double distance = SeaTerrain.shoreDistance(c, seed, x, z);
            if (!SeaTerrain.contains(c, x, z) || distance < 48 || distance > c.beachWidth - 24 || SeaTerrain.unit(h) > c.palmChance) {
                continue;
            }
            Palm palm = PalmTemplates.PALMS.get(palmVariant(h, PalmTemplates.PALMS.size()));
            int rotation = (int) ((h >>> 5) & 3);
            boolean intersects = false;
            for (Voxel v : palm.blocks) {
                int[] offset = rotate(v.x, v.z, rotation);
                int bx = x + offset[0], bz = z + offset[1];
                if (bx >= sx && bx < sx + 16 && bz >= sz && bz < sz + 16) {
                    intersects = true;
                    break;
                }
            }
            if (!intersects) continue;
            int base = Integer.MIN_VALUE;
            boolean invalidRoot = false;
            List<int[]> roots = new ArrayList<>();
            for (Voxel root : palm.roots) {
                int[] offset = rotate(root.x, root.z, rotation);
                int bx = x + offset[0], bz = z + offset[1];
                ChunkAccess rootChunk = world.getChunk(bx >> 4, bz >> 4);
                int ground = SeaGeneration.preservesMainland(rootChunk, bx, bz) ? Integer.MIN_VALUE : sandHeight(rootChunk, bx, bz);
                if (ground == Integer.MIN_VALUE) {
                    invalidRoot = true;
                    break;
                }
                BlockState above = rootChunk.getBlockState(new BlockPos(bx, ground + 1, bz));
                if (!above.isAir() && !above.is(Blocks.DEAD_BUSH) && !above.is(Blocks.JUNGLE_WOOD)) {
                    invalidRoot = true;
                    break;
                }
                roots.add(new int[]{bx, bz, ground});
                base = Math.max(base, ground + 1);
            }
            if (invalidRoot || base == Integer.MIN_VALUE || base >= chunk.getMinY() + chunk.getHeight() - 26) continue;
            for (int i = 0; i < roots.size(); i++) {
                int[] root = roots.get(i);
                if (root[0] < sx || root[0] >= sx + 16 || root[1] < sz || root[1] >= sz + 16) continue;
                BlockState rootState = palm.roots.get(i).state;
                for (int y = root[2] + 1; y < base; y++) {
                    chunk.setBlockState(pos.set(root[0], y, root[1]), rootState, 0);
                }
            }
            for (Voxel v : palm.blocks) {
                int[] offset = rotate(v.x, v.z, rotation);
                int vx = offset[0], vz = offset[1];
                int bx = x + vx, bz = z + vz, by = base + v.y;
                if (bx < sx || bx >= sx + 16 || bz < sz || bz >= sz + 16 ||
                        by >= chunk.getMinY() + chunk.getHeight() || !SeaTerrain.contains(c, bx, bz)) {
                    continue;
                }
                BlockState state = v.state;
                if ((rotation & 1) != 0 && state.hasProperty(BlockStateProperties.AXIS)) {
                    Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
                    if (axis != Direction.Axis.Y) {
                        state = state.setValue(BlockStateProperties.AXIS, axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
                    }
                }
                BlockState existing = chunk.getBlockState(pos.set(bx, by, bz));
                if (existing.isAir() || existing.is(Blocks.DEAD_BUSH)) chunk.setBlockState(pos, state, 0);
            }
        }
    }

    /** The underwater edge has a depth gate; the floor interior supports plants at any bed height. */
    public static double vegetationDensity(SeaConfig config, long seed, int x, int z, int groundY) {
        if (!SeaTerrain.contains(config, x, z)) return 0;
        double distance = SeaTerrain.shoreDistance(config, seed, x, z);
        if (distance < config.beachWidth) return 0;
        double depth = SeaTerrain.vegetationDensity(groundY);
        double floorDistance = distance - config.beachWidth - config.underwaterSlopeWidth;
        return floorDistance <= 0 ? depth : Math.max(depth, SeaTerrain.smooth(floorDistance / 64.0));
    }

    private static boolean sourceWater(BlockState state) {
        return state.is(Blocks.WATER) && state.getValue(LiquidBlock.LEVEL) == 0;
    }

    static int kelpLength(SeaConfig config, boolean cold, long hash) {
        int max = cold ? config.coldKelpMaxHeight : config.kelpMaxHeight;
        double height = .2 + .8 * SeaTerrain.unit(SeaTerrain.hash(hash, 7, 9)) * SeaTerrain.unit(SeaTerrain.hash(hash, 13, 5));
        if (!cold) return 2 + (int) Math.round(height * (max - 2));
        int previousMax = Math.max(2, (int) Math.round(max / 1.2));
        int previousLength = 2 + (int) Math.round(height * (previousMax - 2));
        return Math.min(max, (int) Math.round(previousLength * 1.2));
    }

    static int palmVariant(long hash, int variantCount) {
        return (int) Long.remainderUnsigned(hash >>> 3, variantCount);
    }

    public static int proceduralPalmCount() {
        return PalmTemplates.PALMS.size();
    }

    private static int[] rotate(int x, int z, int rotation) {
        for (int r = 0; r < rotation; r++) {
            int old = x;
            x = -z;
            z = old;
        }
        return new int[]{x, z};
    }

    private static int landHeight(ChunkAccess chunk, long seed, int x, int z) {
        SeaConfig c = GreatSea.CONFIG;
        if (!SeaTerrain.contains(c, x, z)) return Integer.MIN_VALUE;
        if (SeaGeneration.preservesMainland(chunk, x, z)) return Integer.MIN_VALUE;
        double distance = SeaTerrain.shoreDistance(c, seed, x, z);
        if (distance < 32 || distance > c.beachWidth - 24) return Integer.MIN_VALUE;
        return sandHeight(chunk, x, z);
    }

    private static int sandHeight(ChunkAccess chunk, int x, int z) {
        int start = chunk.getMinY() + chunk.getHeight() - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = start; y >= chunk.getMinY(); y--) {
            if (chunk.getBlockState(p.set(x, y, z)).is(Blocks.SAND)) return y;
        }
        return Integer.MIN_VALUE;
    }

    private interface Candidate { void place(int x, int z, long h); }

    private static void grid(ChunkAccess chunk, long seed, int spacing, int margin, Candidate callback) {
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        for (int gz = Math.floorDiv(sz - margin, spacing); gz <= Math.floorDiv(sz + 15 + margin, spacing); gz++) {
            for (int gx = Math.floorDiv(sx - margin, spacing); gx <= Math.floorDiv(sx + 15 + margin, spacing); gx++) {
                long h = SeaTerrain.hash(seed, gx, gz);
                int x = gx * spacing + (int) (SeaTerrain.unit(SeaTerrain.hash(h, 1, 0)) * spacing);
                int z = gz * spacing + (int) (SeaTerrain.unit(SeaTerrain.hash(h, 0, 1)) * spacing);
                callback.place(x, z, h);
            }
        }
    }

    private static List<Palm> loadPalms() {
        InputStream stream = SeaDecoration.class.getResourceAsStream("/assets/greatsea/palms.json");
        if (stream != null) {
            List<Palm> trees = new ArrayList<>();
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                for (var element : JsonParser.parseReader(reader).getAsJsonArray()) {
                    JsonObject tree = element.getAsJsonObject();
                    List<BlockState> palette = new ArrayList<>();
                    for (var entry : tree.getAsJsonArray("palette")) {
                        JsonObject definition = entry.getAsJsonObject();
                        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(definition.get("Name").getAsString()));
                        BlockState state = block.defaultBlockState();
                        if (definition.has("Properties")) {
                            for (var property : definition.getAsJsonObject("Properties").entrySet()) {
                                state = applyProperty(state, property.getKey(), property.getValue().getAsString());
                            }
                        }
                        palette.add(state);
                    }
                    List<Voxel> voxels = new ArrayList<>();
                    for (var entry : tree.getAsJsonArray("blocks")) {
                        JsonArray a = entry.getAsJsonArray();
                        voxels.add(new Voxel(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), palette.get(a.get(3).getAsInt())));
                    }
                    List<Voxel> roots = voxels.stream().filter(v -> v.y == 0 && v.state.is(Blocks.JUNGLE_WOOD)).toList();
                    if (!roots.isEmpty()) trees.add(new Palm(List.copyOf(voxels), roots));
                }
                if (!trees.isEmpty()) return List.copyOf(trees);
            } catch (Exception e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        return generateProceduralPalms();
    }

    /** Original procedural generator replacing omitted palm schematic assets with 8 varied tropical palms. */
    private static List<Palm> generateProceduralPalms() {
        List<Palm> palms = new ArrayList<>(8);
        BlockState wood = Blocks.JUNGLE_WOOD.defaultBlockState();
        BlockState leaves = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int[][] configs = {
                {8, 2, 1, 5},
                {10, 3, -1, 5},
                {11, 4, 2, 6},
                {9, 1, -2, 5},
                {12, 3, 2, 6},
                {13, -3, 1, 6},
                {7, 2, 0, 4},
                {11, -2, -2, 5}
        };
        for (int v = 0; v < configs.length; v++) {
            int height = configs[v][0];
            int leanX = configs[v][1];
            int leanZ = configs[v][2];
            int frondLen = configs[v][3];
            Map<Long, Voxel> map = new LinkedHashMap<>();

            // Root flare at y = 0 ensures valid grounding on beach sand
            putVoxel(map, 0, 0, 0, wood);
            if ((v & 1) == 0) {
                putVoxel(map, Integer.signum(leanX == 0 ? 1 : leanX), 0, 0, wood);
            }
            if ((v & 2) != 0) {
                putVoxel(map, 0, 0, Integer.signum(leanZ == 0 ? 1 : leanZ), wood);
            }

            int cx = 0, cz = 0;
            for (int y = 1; y <= height; y++) {
                double t = y / (double) height;
                int nx = (int) Math.round(leanX * t * t);
                int nz = (int) Math.round(leanZ * t * t);
                // Keep 6-connected / stepped trunk continuity
                while (cx != nx) {
                    cx += Integer.signum(nx - cx);
                    putVoxel(map, cx, y - 1, cz, wood);
                }
                while (cz != nz) {
                    cz += Integer.signum(nz - cz);
                    putVoxel(map, cx, y - 1, cz, wood);
                }
                putVoxel(map, cx, y, cz, wood);
            }

            // Central crown and 8 arching fronds
            int topY = height + 1;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    putVoxel(map, cx + dx, topY, cz + dz, leaves);
                }
            }
            putVoxel(map, cx, topY + 1, cz, leaves);
            putVoxel(map, cx, height, cz, wood);

            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
            for (int d = 0; d < dirs.length; d++) {
                int len = d < 4 ? frondLen : Math.max(3, frondLen - 1);
                for (int step = 1; step <= len; step++) {
                    int fx = cx + dirs[d][0] * step;
                    int fz = cz + dirs[d][1] * step;
                    int fy = topY + (step <= 2 ? 1 : 0) - Math.max(0, step - 3);
                    putVoxel(map, fx, fy, fz, leaves);
                    if (step >= 2 && step < len && d < 4) {
                        putVoxel(map, fx + (dirs[d][0] == 0 ? 1 : 0), fy, fz + (dirs[d][1] == 0 ? 1 : 0), leaves);
                        putVoxel(map, fx - (dirs[d][0] == 0 ? 1 : 0), fy, fz - (dirs[d][1] == 0 ? 1 : 0), leaves);
                    }
                }
            }

            List<Voxel> voxels = List.copyOf(map.values());
            List<Voxel> roots = voxels.stream().filter(vx -> vx.y == 0 && vx.state.is(Blocks.JUNGLE_WOOD)).toList();
            palms.add(new Palm(voxels, roots));
        }
        return List.copyOf(palms);
    }

    private static void putVoxel(Map<Long, Voxel> map, int x, int y, int z, BlockState state) {
        long key = BlockPos.asLong(x + 64, y + 64, z + 64);
        map.putIfAbsent(key, new Voxel(x, y, z, state));
    }

    private static <T extends Comparable<T>> BlockState applyProperty(BlockState state, String name, String value) {
        @SuppressWarnings("unchecked")
        Property<T> property = (Property<T>) state.getBlock().getStateDefinition().getProperty(name);
        if (property == null) throw new IllegalArgumentException("Unknown palm block property " + name);
        T parsed = property.getValue(value).orElseThrow();
        return state.setValue(property, parsed);
    }
}
