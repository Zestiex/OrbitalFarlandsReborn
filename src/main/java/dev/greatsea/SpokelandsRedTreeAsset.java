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

/** Eight procedural Red Plains ashen/pale-oak twisted trees with crimson/moss accents. */
final class SpokelandsRedTreeAsset {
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
        InputStream stream = SpokelandsRedTreeAsset.class.getResourceAsStream("/assets/unstableterrain/spokelands/red-tree.json.gz");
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
        return generateProceduralRedTrees();
    }

    @SuppressWarnings("unchecked")
    private static List<List<Voxel>[]> generateProceduralRedTrees() {
        var trees = new ArrayList<List<Voxel>[]>(8);
        BlockState wood = Blocks.PALE_OAK_WOOD.defaultBlockState();
        BlockState coral = Blocks.DEAD_BRAIN_CORAL_BLOCK.defaultBlockState();
        BlockState wart = Blocks.NETHER_WART_BLOCK.defaultBlockState();
        BlockState leaves = Blocks.PALE_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

        for (int t = 0; t < 8; t++) {
            Map<Long, Voxel> map = new LinkedHashMap<>();
            int height = 7 + (t % 4) * 2;
            int leanX = (t & 1) == 0 ? 1 : -1;
            int leanZ = (t & 2) == 0 ? 1 : 0;
            for (int y = 0; y <= height; y++) {
                int x = (leanX * y) / 4;
                int z = (leanZ * y) / 4;
                put(map, x, y, z, (y % 3 == 0 && y > 0) ? coral : wood);
                if (y == 0) {
                    put(map, 1, 0, 0, wood);
                    put(map, -1, 0, 0, wood);
                }
            }
            int tx = (leanX * height) / 4, tz = (leanZ * height) / 4;
            for (int b = 0; b < 4; b++) {
                int bx = tx + (b == 0 ? 2 : b == 1 ? -2 : 0);
                int bz = tz + (b == 2 ? 2 : b == 3 ? -2 : 0);
                int by = height - 1 + (b & 1);
                put(map, (tx + bx) / 2, by, (tz + bz) / 2, wood);
                put(map, bx, by + 1, bz, coral);
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (Math.abs(dx) + Math.abs(dz) <= 2) {
                            putIfAbsent(map, bx + dx, by + 2, bz + dz, ((dx + dz + t) & 3) == 0 ? leaves : wart);
                        }
                    }
                }
            }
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

    private static void put(Map<Long, Voxel> map, int x, int y, int z, BlockState s) {
        map.put(BlockPos.asLong(x + 64, y + 64, z + 64), new Voxel(x, y, z, s));
    }

    private static void putIfAbsent(Map<Long, Voxel> map, int x, int y, int z, BlockState s) {
        map.putIfAbsent(BlockPos.asLong(x + 64, y + 64, z + 64), new Voxel(x, y, z, s));
    }
}
