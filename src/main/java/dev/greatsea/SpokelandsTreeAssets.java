package dev.greatsea;

import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** Twenty procedural Dark Forest twisted trees (fallback when binary schematic omitted). */
final class SpokelandsTreeAssets {
    record Voxel(int x, int y, int z, BlockState state) {}

    interface Sink { void put(int x, int y, int z, BlockState state); }

    private static final List<List<Voxel>[]> TREES = load();

    static int count() {
        return TREES.size();
    }

    static int index(long hash) {
        return (int) Long.remainderUnsigned(SeaTerrain.hash(hash, 3401, 71), TREES.size());
    }

    static void place(long hash, int x, int y, int z, Sink sink) {
        int rotation = (int) (SeaTerrain.hash(hash, 3402, 71) & 3);
        for (var v : TREES.get(index(hash))[rotation]) sink.put(x + v.x, y + v.y, z + v.z, v.state);
    }

    @SuppressWarnings("unchecked")
    private static List<List<Voxel>[]> load() {
        InputStream stream = SpokelandsTreeAssets.class.getResourceAsStream("/assets/unstableterrain/spokelands/dark-trees.json.gz");
        if (stream != null) {
            try (var input = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
                var root = JsonParser.parseReader(input).getAsJsonObject();
                var palette = new ArrayList<BlockState>();
                for (var entry : root.getAsJsonArray("palette")) {
                    palette.add(FarlandsChunkTemplate.parseState(entry.toString()));
                }
                var trees = new ArrayList<List<Voxel>[]>();
                for (var element : root.getAsJsonArray("trees")) {
                    List<Voxel>[] rotations = new List[4];
                    for (int i = 0; i < 4; i++) rotations[i] = new ArrayList<>();
                    for (var entry : element.getAsJsonObject().getAsJsonArray("blocks")) {
                        var a = entry.getAsJsonArray();
                        int x = a.get(0).getAsInt(), y = a.get(1).getAsInt(), z = a.get(2).getAsInt();
                        var state = palette.get(a.get(3).getAsInt());
                        for (int i = 0; i < 4; i++) {
                            int rx = i == 0 ? x : i == 1 ? -z : i == 2 ? -x : z;
                            int rz = i == 0 ? z : i == 1 ? x : i == 2 ? -z : -x;
                            rotations[i].add(new Voxel(rx, y, rz, state.rotate(Rotation.values()[i])));
                        }
                    }
                    for (int i = 0; i < 4; i++) rotations[i] = List.copyOf(rotations[i]);
                    trees.add(rotations);
                }
                return List.copyOf(trees);
            } catch (Exception e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        return generateProceduralTrees();
    }

    @SuppressWarnings("unchecked")
    private static List<List<Voxel>[]> generateProceduralTrees() {
        var trees = new ArrayList<List<Voxel>[]>(20);
        BlockState darkWood = Blocks.DARK_OAK_WOOD.defaultBlockState();
        BlockState darkLeaves = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        BlockState paleLeaves = Blocks.PALE_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

        for (int t = 0; t < 20; t++) {
            long seed = 0x4441524B54524545L + t * 997L;
            Map<Long, Voxel> map = new LinkedHashMap<>();
            int height = 10 + (t % 7) * 2;
            int leanX = (t % 3) - 1;
            int leanZ = ((t / 3) % 3) - 1;
            for (int y = 0; y <= height; y++) {
                double p = y / (double) height;
                int tx = (int) Math.round(leanX * p * 2.0);
                int tz = (int) Math.round(leanZ * p * 2.0);
                int r = y <= 2 ? 1 : 0;
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.abs(dx) + Math.abs(dz) <= (y == 0 ? 2 : 1)) {
                            put(map, tx + dx, y, tz + dz, darkWood);
                        }
                    }
                }
            }
            int topX = leanX * 2, topZ = leanZ * 2;
            int branches = 3 + (t % 3);
            for (int b = 0; b < branches; b++) {
                double ang = (b * Math.PI * 2 / branches) + SeaTerrain.unit(SeaTerrain.hash(seed, b, 1)) * 0.6;
                int blen = 4 + (int) (3 * SeaTerrain.unit(SeaTerrain.hash(seed, b, 2)));
                int sy = height - 2 - (b % 3);
                for (int s = 1; s <= blen; s++) {
                    int bx = topX + (int) Math.round(Math.cos(ang) * s);
                    int bz = topZ + (int) Math.round(Math.sin(ang) * s);
                    int by = sy + (s / 2);
                    put(map, bx, by, bz, darkWood);
                    if (s >= blen - 1) {
                        canopy(map, bx, by + 1, bz, 4, (t & 1) == 0 ? darkLeaves : paleLeaves);
                    }
                }
            }
            canopy(map, topX, height + 2, topZ, 5, darkLeaves);

            List<Voxel>[] rotations = new List[4];
            for (int i = 0; i < 4; i++) rotations[i] = new ArrayList<>();
            for (var v : map.values()) {
                for (int i = 0; i < 4; i++) {
                    int rx = i == 0 ? v.x : i == 1 ? -v.z : i == 2 ? -v.x : v.z;
                    int rz = i == 0 ? v.z : i == 1 ? v.x : i == 2 ? -v.z : -v.x;
                    rotations[i].add(new Voxel(rx, v.y, rz, v.state.rotate(Rotation.values()[i])));
                }
            }
            for (int i = 0; i < 4; i++) rotations[i] = List.copyOf(rotations[i]);
            trees.add(rotations);
        }
        return List.copyOf(trees);
    }

    private static void canopy(Map<Long, Voxel> map, int ox, int oy, int oz, int rad, BlockState leaf) {
        for (int dy = -1; dy <= 2; dy++) {
            double r = rad * (dy == 2 ? 0.55 : dy == 1 ? 0.85 : 1.0);
            int ir = (int) Math.ceil(r);
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    if (dx * dx + dz * dz <= r * r + 0.25) putIfAbsent(map, ox + dx, oy + dy, oz + dz, leaf);
                }
            }
        }
    }

    private static void put(Map<Long, Voxel> map, int x, int y, int z, BlockState s) {
        map.put(BlockPos.asLong(x + 64, y + 64, z + 64), new Voxel(x, y, z, s));
    }

    private static void putIfAbsent(Map<Long, Voxel> map, int x, int y, int z, BlockState s) {
        map.putIfAbsent(BlockPos.asLong(x + 64, y + 64, z + 64), new Voxel(x, y, z, s));
    }
}
