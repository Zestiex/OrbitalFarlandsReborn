package dev.greatsea;

import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** Twenty procedural Rainbow Forest trees (replacement for omitted external tree pack). */
final class SpokelandsRainbowTreeAssets {
    record Voxel(int x, int y, int z, BlockState state) {}

    interface Sink { void put(int x, int y, int z, BlockState state); }

    private static final List<List<Voxel>[]> TREES = load();
    private static final Set<Block> BLOCKS = blocks();

    private static Set<Block> blocks() {
        var result = new HashSet<Block>();
        for (var rotations : TREES) {
            for (var voxel : rotations[0]) result.add(voxel.state().getBlock());
        }
        return Set.copyOf(result);
    }

    static boolean uses(BlockState state) {
        return BLOCKS.contains(state.getBlock());
    }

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
        InputStream stream = SpokelandsRainbowTreeAssets.class.getResourceAsStream("/assets/unstableterrain/spokelands/rainbow-trees.json.gz");
        if (stream != null) {
            try (var input = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
                var root = JsonParser.parseReader(input).getAsJsonObject();
                var palette = new ArrayList<BlockState>();
                for (var entry : root.getAsJsonArray("palette")) {
                    BlockState state = FarlandsChunkTemplate.parseState(entry.toString());
                    if (state.getBlock() instanceof LeavesBlock) {
                        state = state.setValue(LeavesBlock.PERSISTENT, true);
                    }
                    palette.add(state);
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
        return generateProceduralRainbowTrees();
    }

    @SuppressWarnings("unchecked")
    private static List<List<Voxel>[]> generateProceduralRainbowTrees() {
        var trees = new ArrayList<List<Voxel>[]>(20);
        BlockState[] woods = {
                Blocks.BIRCH_WOOD.defaultBlockState(),
                Blocks.OAK_WOOD.defaultBlockState(),
                Blocks.CHERRY_WOOD.defaultBlockState(),
                Blocks.ACACIA_WOOD.defaultBlockState()
        };
        BlockState[] canopies = {
                Blocks.WOOL.red().defaultBlockState(),
                Blocks.WOOL.orange().defaultBlockState(),
                Blocks.WOOL.yellow().defaultBlockState(),
                Blocks.WOOL.lime().defaultBlockState(),
                Blocks.WOOL.cyan().defaultBlockState(),
                Blocks.WOOL.lightBlue().defaultBlockState(),
                Blocks.WOOL.magenta().defaultBlockState(),
                Blocks.WOOL.pink().defaultBlockState(),
                Blocks.WOOL.purple().defaultBlockState(),
                Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
                Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)
        };
        for (int t = 0; t < 20; t++) {
            Map<Long, Voxel> map = new LinkedHashMap<>();
            BlockState wood = woods[t % woods.length];
            BlockState primary = canopies[t % canopies.length];
            BlockState accent = canopies[(t + 3) % canopies.length];
            int height = 8 + (t % 6) * 2;
            for (int y = 0; y <= height; y++) {
                put(map, 0, y, 0, wood);
                if (y <= 1) {
                    put(map, 1, 0, 0, wood);
                    put(map, -1, 0, 0, wood);
                }
            }
            int crownRad = 4 + (t % 3);
            int baseY = height - 2;
            for (int dy = 0; dy <= 5; dy++) {
                double r = crownRad * (1.0 - Math.abs(dy - 2.0) / 4.2);
                int ir = (int) Math.ceil(r);
                for (int dx = -ir; dx <= ir; dx++) {
                    for (int dz = -ir; dz <= ir; dz++) {
                        if (dx * dx + dz * dz <= r * r + 0.3) {
                            BlockState s = ((dy + dx + dz + t) % 5 == 0) ? accent : primary;
                            putIfAbsent(map, dx, baseY + dy, dz, s);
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
