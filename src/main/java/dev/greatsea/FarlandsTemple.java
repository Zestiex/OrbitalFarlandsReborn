package dev.greatsea;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Procedural / templated Farlands temple landmark on the east Split route. */
final class FarlandsTemple {
    static final FarlandsChunkTemplate SAMPLE = FarlandsChunkTemplate.load("lakerek-temple");
    static final int BASE_Y = 169;
    static final int OFFSET_X = 114;

    static int center() {
        return FarlandsTerrain.end(FarlandsTerrain.Stage.SPLIT) - 512;
    }

    static int a(int x, int z) {
        return FarlandsWorld.project(x, z).depth() - center() + OFFSET_X;
    }

    static int b(int x, int z) {
        return FarlandsWorld.project(x, z).tangent() + SAMPLE.depth / 2;
    }

    static boolean footprint(int x, int z) {
        int a = a(x, z), b = b(x, z);
        return StructurePolicy.enabled() && FarlandsOrbitals.face(x, z) == 0 && FarlandsWorld.contains(x, z) &&
                FarlandsTerrain.stage(x, z) == FarlandsTerrain.Stage.SPLIT &&
                a >= 0 && a < SAMPLE.width && b >= 0 && b < SAMPLE.depth;
    }

    static boolean contains(int x, int y, int z) {
        return footprint(x, z) && y >= BASE_Y && y < BASE_Y + SAMPLE.height &&
                (SAMPLE.material(a(x, z), y - BASE_Y, b(x, z)) != 0 || Math.hypot(a(x, z) - 114, b(x, z) - 79) <= 79);
    }

    static int material(int x, int y, int z) {
        return SAMPLE.material(a(x, z), y - BASE_Y, b(x, z)) == 0 ? 0 : 41;
    }

    static BlockState state(int x, int y, int z) {
        var s = SAMPLE.state(a(x, z), y - BASE_Y, b(x, z));
        if (Math.abs((long) x) >= Math.abs((long) z)) return x < 0 ? s.mirror(Mirror.FRONT_BACK) : s;
        s = s.mirror(Mirror.LEFT_RIGHT).rotate(Rotation.CLOCKWISE_90);
        return z < 0 ? s.mirror(Mirror.LEFT_RIGHT) : s;
    }

    private static final class Data {
        static final List<CompoundTag> TILES = loadTiles();
        static final Map<Integer, List<CompoundTag>> BY_COLUMN = new HashMap<>();

        static {
            for (var n : TILES) {
                BY_COLUMN.computeIfAbsent(n.getIntOr("x", 0) + SAMPLE.width * n.getIntOr("z", 0), k -> new ArrayList<>()).add(n);
            }
        }

        private static List<CompoundTag> loadTiles() {
            InputStream stream = FarlandsTemple.class.getResourceAsStream("/assets/unstableterrain/farlands/lakerek-temple-tiles.snbt.gz");
            if (stream != null) {
                try (var reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8))) {
                    var result = new ArrayList<CompoundTag>();
                    for (String line; (line = reader.readLine()) != null; ) {
                        result.add(TagParser.parseCompoundFully(line));
                    }
                    return List.copyOf(result);
                } catch (Exception e) {
                    throw new IllegalStateException("Cannot load temple block entities", e);
                }
            }
            // Matching sanctuary treasure chests in ProceduralFarlandsTemplates.lakerekTemple()
            List<CompoundTag> result = new ArrayList<>(2);
            int[][] coords = {{116, 4, 79}, {114, 4, 81}};
            for (int i = 0; i < coords.length; i++) {
                var c = new CompoundTag();
                c.putString("id", "minecraft:chest");
                c.putInt("x", coords[i][0]);
                c.putInt("y", coords[i][1]);
                c.putInt("z", coords[i][2]);
                c.putString("LootTable", "minecraft:chests/end_city_treasure");
                c.putLong("LootTableSeed", 0x4C414B4552454BL + i * 97L);
                result.add(c);
            }
            return List.copyOf(result);
        }
    }

    static List<CompoundTag> tiles() {
        return Data.TILES;
    }

    static void populate(ChunkAccess chunk) {
        if (!StructurePolicy.enabled()) return;
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        int startA = a(sx, sz), endA = a(sx + 15, sz + 15), startB = b(sx, sz), endB = b(sx + 15, sz + 15);
        if (Math.max(startA, endA) < 0 || Math.min(startA, endA) >= SAMPLE.width ||
                Math.max(startB, endB) < 0 || Math.min(startB, endB) >= SAMPLE.depth) {
            return;
        }
        for (int z = sz; z < sz + 16; z++) {
            for (int x = sx; x < sx + 16; x++) {
                if (!footprint(x, z)) continue;
                for (var source : Data.BY_COLUMN.getOrDefault(a(x, z) + SAMPLE.width * b(x, z), List.of())) {
                    var n = source.copy();
                    n.putInt("x", x);
                    n.putInt("y", BASE_Y + source.getIntOr("y", 0));
                    n.putInt("z", z);
                    chunk.setBlockEntityNbt(n);
                }
            }
        }
    }
}
