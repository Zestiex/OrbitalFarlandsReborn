package dev.greatsea;

import com.google.gson.JsonParser;
import java.io.DataInputStream;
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
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Continuous, seeded Underworld shelves and crystal clusters (procedural replacement for omitted assets). */
public final class UnderworldTerrain {
    public static final int MIN_Y = -320, TOP_Y = -128, SURFACE_BASE = -225;
    private static final double REFERENCE_ANCHOR = 95;
    private static final double SOUL_SAND_WEIGHT_BONUS = .175;
    public static final int CRYSTAL_SPACING = 256;
    public static final double CRYSTAL_CHANCE = .4284;

    private record Grid(int size, int step, float[] heights, byte[] materials, byte[] thickness) {}

    public record Column(int top, int bottom, int material) {}

    public record CrystalCandidate(int x, int z, int variant, int rotation, long hash) {}

    private record Voxel(int x, int y, int z, BlockState state) {}

    private record Crystal(List<Voxel> blocks, List<Voxel> roots) {}

    private static final Grid GRID = loadGrid();
    private static final ThreadLocal<LinkedHashMap<Long, Column>> COLUMNS = ThreadLocal.withInitial(LinkedHashMap::new);
    private static final ThreadLocal<Long> COLUMN_SEED = ThreadLocal.withInitial(() -> Long.MIN_VALUE);

    private static final class Models {
        private static final List<Crystal> CRYSTALS = loadCrystals();
    }

    private UnderworldTerrain() {}

    public static int proceduralCrystalCount() {
        return Models.CRYSTALS.size();
    }

    public static int gridSize() {
        return GRID.size;
    }

    private static double mirror(double v) {
        double period = 2.0 * (GRID.size - 1);
        v -= Math.floor(v / period) * period;
        return v < GRID.size - 1 ? v : period - v;
    }

    private static int index(int x, int z) {
        return reflect(z, GRID.size) * GRID.size + reflect(x, GRID.size);
    }

    private static int reflect(int value, int size) {
        int period = 2 * (size - 1);
        value = Math.floorMod(value, period);
        return value >= size ? period - value : value;
    }

    private static double cubic(double a, double b, double c, double d, double t) {
        return b + .5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
    }

    private static double sample(double x, double z, boolean thickness) {
        x = mirror(x / GRID.step);
        z = mirror(z / GRID.step);
        int ix = (int) x, iz = (int) z;
        double[] row = new double[4];
        for (int k = -1; k <= 2; k++) {
            double[] v = new double[4];
            for (int j = -1; j <= 2; j++) {
                int index = index(ix + j, iz + k);
                v[j + 1] = thickness ? Byte.toUnsignedInt(GRID.thickness[index]) : GRID.heights[index];
            }
            row[k + 1] = cubic(v[0], v[1], v[2], v[3], x - ix);
        }
        return cubic(row[0], row[1], row[2], row[3], z - iz);
    }

    private record Point(double x, double z) {}

    private static Point coordinates(long seed, int x, int z) {
        double dx = 140 * SeaTerrain.noise(seed + 8101, x, z, 640);
        double dz = 140 * SeaTerrain.noise(seed + 8102, x, z, 640);
        return new Point(x * .8 + z * .6 + dx + SeaTerrain.unit(SeaTerrain.hash(seed, 81, 13)) * 8192,
                z * .8 - x * .6 + dz + SeaTerrain.unit(SeaTerrain.hash(seed, 17, 83)) * 8192);
    }

    private static double profile(long seed, int x, int z, Point p) {
        double primary = sample(p.x, p.z, false), secondary = sample(-p.z + 347, p.x + 631, false);
        return SURFACE_BASE + (.86 * primary + .14 * secondary - REFERENCE_ANCHOR) +
                4 * SeaTerrain.noise(seed + 8110, x, z, 512) + 1.3 * SeaTerrain.noise(seed + 8111, x, z, 96);
    }

    public static double height(long seed, int x, int z) {
        return profile(seed, x, z, coordinates(seed, x, z));
    }

    public static Column column(long seed, int x, int z) {
        var cache = COLUMNS.get();
        if (COLUMN_SEED.get() != seed) {
            cache.clear();
            COLUMN_SEED.set(seed);
        }
        long key = ((long) x << 32) ^ (z & 0xffffffffL);
        Column existing = cache.get(key);
        if (existing != null) return existing;
        Point p = coordinates(seed, x, z);
        int top = (int) Math.round(profile(seed, x, z, p));
        double depth = .86 * sample(p.x, p.z, true) + .14 * sample(-p.z + 347, p.x + 631, true);
        int bottom = top - Math.max(5, (int) Math.round(depth)) + 1;
        double gx = mirror(p.x / GRID.step), gz = mirror(p.z / GRID.step);
        int ix = (int) gx, iz = (int) gz, material = 0;
        double largest = 0;
        for (int type = 1; type <= 2; type++) {
            double a = GRID.materials[index(ix, iz)] == type ? 1 : 0;
            double b = GRID.materials[index(ix + 1, iz)] == type ? 1 : 0;
            double d = GRID.materials[index(ix, iz + 1)] == type ? 1 : 0;
            double e = GRID.materials[index(ix + 1, iz + 1)] == type ? 1 : 0;
            double weight = SeaTerrain.lerp(SeaTerrain.lerp(a, b, gx - ix), SeaTerrain.lerp(d, e, gx - ix), gz - iz);
            if (type == 2 && weight > 0) weight += SOUL_SAND_WEIGHT_BONUS;
            if (weight > .45 && weight > largest) {
                material = type;
                largest = weight;
            }
        }
        Column result = new Column(top, bottom, material);
        if (cache.size() >= 4096) cache.clear();
        cache.put(key, result);
        return result;
    }

    public static BlockState state(long seed, int x, int y, int z) {
        if (y >= 0) throw new IllegalArgumentException("Underworld state is only valid below the Nether");
        if (y >= TOP_Y || y < MIN_Y) return Blocks.AIR.defaultBlockState();
        Column c = column(seed, x, z);
        if (y > c.top || y < c.bottom) return Blocks.AIR.defaultBlockState();
        return surface(c.material);
    }

    private static BlockState surface(int material) {
        return switch (material) {
            case 1 -> Blocks.SOUL_SOIL.defaultBlockState();
            case 2 -> Blocks.SOUL_SAND.defaultBlockState();
            default -> Blocks.MUD.defaultBlockState();
        };
    }

    public static ChunkAccess fill(ChunkAccess chunk, long seed) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = sx + dx, z = sz + dz;
                Column c = column(seed, x, z);
                BlockState soil = surface(c.material);
                for (int y = chunk.getMinY(); y < 0; y++) {
                    BlockState block = y >= c.bottom && y <= c.top ? soil : Blocks.AIR.defaultBlockState();
                    if (!chunk.getBlockState(p.set(x, y, z)).equals(block)) chunk.setBlockState(p, block, 0);
                }
            }
        }
        return chunk;
    }

    public static CrystalCandidate crystalCandidate(long seed, int gx, int gz) {
        long h = SeaTerrain.hash(seed + 8301, gx, gz);
        int x = gx * CRYSTAL_SPACING + CRYSTAL_SPACING / 2 + (int) Math.floor((SeaTerrain.unit(SeaTerrain.hash(h, 1, 0)) - .5) * 176);
        int z = gz * CRYSTAL_SPACING + CRYSTAL_SPACING / 2 + (int) Math.floor((SeaTerrain.unit(SeaTerrain.hash(h, 0, 1)) - .5) * 176);
        return new CrystalCandidate(x, z, (int) Long.remainderUnsigned(h >>> 3, 6), (int) ((h >>> 7) & 3), h);
    }

    private static int[] rotate(int x, int z, int rotation) {
        for (int i = 0; i < rotation; i++) {
            int old = x;
            x = -z;
            z = old;
        }
        return new int[]{x, z};
    }

    public static void decorate(ChunkAccess chunk, WorldGenLevel world) {
        long seed = world.getSeed();
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int gz = Math.floorDiv(sz - 14, CRYSTAL_SPACING); gz <= Math.floorDiv(sz + 29, CRYSTAL_SPACING); gz++) {
            for (int gx = Math.floorDiv(sx - 14, CRYSTAL_SPACING); gx <= Math.floorDiv(sx + 29, CRYSTAL_SPACING); gx++) {
                var candidate = crystalCandidate(seed, gx, gz);
                if (SeaTerrain.unit(candidate.hash) > CRYSTAL_CHANCE) continue;
                Crystal model = Models.CRYSTALS.get(candidate.variant);
                int base = column(seed, candidate.x, candidate.z).top - 2;
                for (Voxel root : model.roots) {
                    int[] r = rotate(root.x, root.z, candidate.rotation);
                    int x = candidate.x + r[0], z = candidate.z + r[1];
                    if (x < sx || x >= sx + 16 || z < sz || z >= sz + 16) continue;
                    for (int y = column(seed, x, z).top + 1; y < base; y++) {
                        chunk.setBlockState(p.set(x, y, z), root.state, 0);
                    }
                }
                for (Voxel v : model.blocks) {
                    int[] r = rotate(v.x, v.z, candidate.rotation);
                    int x = candidate.x + r[0], z = candidate.z + r[1], y = base + v.y;
                    if (x >= sx && x < sx + 16 && z >= sz && z < sz + 16 && y < TOP_Y && y >= chunk.getMinY()) {
                        chunk.setBlockState(p.set(x, y, z), v.state, 0);
                    }
                }
            }
        }
    }

    private static Grid loadGrid() {
        InputStream stream = UnderworldTerrain.class.getResourceAsStream("/assets/greatsea/underworld/terrain.bin");
        if (stream != null) {
            try (var in = new DataInputStream(stream)) {
                if (in.readInt() != 0x554e4452) throw new IllegalArgumentException("Invalid Underworld terrain data");
                int size = in.readInt(), step = in.readInt();
                in.readInt();
                in.readInt();
                if (size != 256 || step != 4) throw new IllegalArgumentException("Unexpected Underworld grid size");
                float[] h = new float[size * size];
                byte[] m = new byte[h.length], d = new byte[h.length];
                for (int i = 0; i < h.length; i++) {
                    h[i] = in.readShort();
                    m[i] = in.readByte();
                    d[i] = in.readByte();
                    if (m[i] == 3) m[i] = 0;
                }
                float[] filtered = new float[h.length];
                byte[] depths = new byte[d.length];
                for (int z = 0; z < size; z++) {
                    for (int x = 0; x < size; x++) {
                        double sum = 0, depth = 0;
                        for (int dz = -1; dz <= 1; dz++) {
                            for (int dx = -1; dx <= 1; dx++) {
                                int weight = (dx == 0 ? 2 : 1) * (dz == 0 ? 2 : 1);
                                int idx = reflect(z + dz, size) * size + reflect(x + dx, size);
                                sum += h[idx] * weight;
                                depth += Byte.toUnsignedInt(d[idx]) * weight;
                            }
                        }
                        filtered[z * size + x] = (float) (sum / 16);
                        depths[z * size + x] = (byte) Math.round(depth / 16);
                    }
                }
                return new Grid(size, step, filtered, m, depths);
            } catch (Exception e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        return generateProceduralGrid();
    }

    /** Original procedural 256x256 step-4 reflected relief grid replacing omitted Underworld binary asset. */
    private static Grid generateProceduralGrid() {
        int size = 256, step = 4;
        float[] rawH = new float[size * size];
        byte[] materials = new byte[size * size];
        byte[] rawD = new byte[size * size];
        long salt = 0x4752454154534541L;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                double wx = x * step, wz = z * step;
                double broad = SeaTerrain.noise(salt + 11, wx, wz, 240);
                double ridge = 1.0 - Math.abs(SeaTerrain.noise(salt + 23, wx * 0.8 + wz * 0.6, wz * 0.8 - wx * 0.6, 110));
                double detail = SeaTerrain.noise(salt + 37, wx, wz, 40);
                double height = REFERENCE_ANCHOR + 19.0 * broad + 15.0 * (ridge - 0.5) + 4.5 * detail;
                double thickNoise = 0.5 + 0.5 * SeaTerrain.noise(salt + 53, wx, wz, 96);
                double thickFine = 0.5 + 0.5 * SeaTerrain.noise(salt + 71, wx, wz, 36);
                int thick = (int) Math.round(9 + 24 * thickNoise + 10 * thickFine);
                double m1 = SeaTerrain.noise(salt + 97, wx, wz, 130);
                double m2 = SeaTerrain.noise(salt + 113, wx, wz, 110);
                byte mat = 0;
                if (m2 > 0.22) mat = 2; // soul sand
                else if (m1 > 0.14) mat = 1; // soul soil
                int idx = z * size + x;
                rawH[idx] = (float) height;
                materials[idx] = mat;
                rawD[idx] = (byte) Math.max(8, Math.min(48, thick));
            }
        }
        float[] filtered = new float[rawH.length];
        byte[] depths = new byte[rawD.length];
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                double sum = 0, depth = 0;
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int weight = (dx == 0 ? 2 : 1) * (dz == 0 ? 2 : 1);
                        int idx = reflect(z + dz, size) * size + reflect(x + dx, size);
                        sum += rawH[idx] * weight;
                        depth += Byte.toUnsignedInt(rawD[idx]) * weight;
                    }
                }
                filtered[z * size + x] = (float) (sum / 16.0);
                depths[z * size + x] = (byte) Math.max(8, Math.min(48, Math.round(depth / 16.0)));
            }
        }
        return new Grid(size, step, filtered, materials, depths);
    }

    private static List<Crystal> loadCrystals() {
        InputStream stream = UnderworldTerrain.class.getResourceAsStream("/assets/greatsea/underworld/crystals.json");
        if (stream != null) {
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var json = JsonParser.parseReader(reader).getAsJsonArray();
                var result = new ArrayList<Crystal>();
                for (var element : json) {
                    var tree = element.getAsJsonObject();
                    var palette = new ArrayList<BlockState>();
                    for (var elementState : tree.getAsJsonArray("palette")) {
                        var def = elementState.getAsJsonObject();
                        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(def.get("Name").getAsString()));
                        BlockState state = block.defaultBlockState();
                        if (def.has("Properties")) {
                            for (var entry : def.getAsJsonObject("Properties").entrySet()) {
                                state = applyProperty(state, entry.getKey(), entry.getValue().getAsString());
                            }
                        }
                        palette.add(state);
                    }
                    var voxels = new ArrayList<Voxel>();
                    var roots = new ArrayList<Voxel>();
                    for (var block : tree.getAsJsonArray("blocks")) {
                        var a = block.getAsJsonArray();
                        var v = new Voxel(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), palette.get(a.get(3).getAsInt()));
                        voxels.add(v);
                        if (v.y == 0) roots.add(v);
                    }
                    result.add(new Crystal(voxels, roots));
                }
                if (!result.isEmpty()) return List.copyOf(result);
            } catch (Exception e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        return generateProceduralCrystals();
    }

    /** Original procedural generator replacing omitted Underworld crystal assets with 6 varied amethyst/prismarine formations. */
    private static List<Crystal> generateProceduralCrystals() {
        List<Crystal> result = new ArrayList<>(6);
        BlockState amethyst = Blocks.AMETHYST_BLOCK.defaultBlockState();
        BlockState budding = Blocks.BUDDING_AMETHYST.defaultBlockState();
        BlockState lantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState prismarine = Blocks.DARK_PRISMARINE.defaultBlockState();
        BlockState clusterUp = Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.UP);
        BlockState budUp = Blocks.LARGE_AMETHYST_BUD.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.UP);

        int[][] variants = {
                {11, 2, 1, 0},
                {14, 3, 2, 1},
                {9, 2, -1, 1},
                {16, 3, 1, -2},
                {12, 2, 0, 2},
                {15, 3, -2, -1}
        };
        for (int v = 0; v < variants.length; v++) {
            int height = variants[v][0];
            int baseRadius = variants[v][1];
            int leanX = variants[v][2];
            int leanZ = variants[v][3];
            Map<Long, Voxel> map = new LinkedHashMap<>();

            // Main tilted crystal spire
            for (int y = 0; y <= height; y++) {
                double t = y / (double) height;
                int cx = (int) Math.round(leanX * t);
                int cz = (int) Math.round(leanZ * t);
                double rad = Math.max(0.5, baseRadius * (1.0 - t * 0.82));
                int ir = (int) Math.ceil(rad);
                for (int dx = -ir; dx <= ir; dx++) {
                    for (int dz = -ir; dz <= ir; dz++) {
                        if (dx * dx + dz * dz <= rad * rad + 0.15) {
                            BlockState mat = (y == height / 2 && dx == 0 && dz == 0) ? lantern
                                    : (y == 0) ? prismarine
                                    : ((dx + dz + y + v) % 7 == 0) ? budding : amethyst;
                            putVoxel(map, cx + dx, y, cz + dz, mat);
                        }
                    }
                }
            }
            putVoxel(map, leanX, height + 1, leanZ, clusterUp);

            // Secondary satellite spires around the base
            int[][] spurs = {{baseRadius, 0}, {-baseRadius, 1}, {0, baseRadius}, {-1, -baseRadius}};
            for (int s = 0; s < spurs.length; s++) {
                int sh = Math.max(3, height / 2 - s + (v % 2));
                int ox = spurs[s][0], oz = spurs[s][1];
                int dirX = Integer.signum(ox), dirZ = Integer.signum(oz);
                for (int y = 0; y <= sh; y++) {
                    int px = ox + (dirX * y) / 3;
                    int pz = oz + (dirZ * y) / 3;
                    putVoxel(map, px, y, pz, y == 0 ? prismarine : amethyst);
                }
                int tipX = ox + (dirX * sh) / 3;
                int tipZ = oz + (dirZ * sh) / 3;
                putVoxel(map, tipX, sh + 1, tipZ, (s & 1) == 0 ? budUp : clusterUp);
            }

            List<Voxel> voxels = List.copyOf(map.values());
            List<Voxel> roots = voxels.stream().filter(vx -> vx.y == 0).toList();
            result.add(new Crystal(voxels, roots));
        }
        return List.copyOf(result);
    }

    private static void putVoxel(Map<Long, Voxel> map, int x, int y, int z, BlockState state) {
        map.put(BlockPos.asLong(x + 64, y + 64, z + 64), new Voxel(x, y, z, state));
    }

    private static <T extends Comparable<T>> BlockState applyProperty(BlockState state, String name, String value) {
        @SuppressWarnings("unchecked")
        Property<T> property = (Property<T>) state.getBlock().getStateDefinition().getProperty(name);
        if (property == null) throw new IllegalArgumentException("Unknown crystal block property " + name);
        T parsed = property.getValue(value).orElseThrow();
        return state.setValue(property, parsed);
    }
}
