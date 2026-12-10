package dev.greatsea;

import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.state.BlockState;

/** Bounded fortress citadel schematic streamed per chunk (procedural when binary asset omitted). */
final class EmpireSchematic {
    private static final String ROOT = "/assets/unstableterrain/farlands/empire/";
    final int width, height, depth;
    final long nonAirBlocks;
    final int blockEntities;
    private final boolean procedural;
    private final String[] descriptions;
    private volatile BlockState[] states;
    private final Map<Long, char[]> chunks = new LinkedHashMap<>(64, .75f, true);
    private final ThreadLocal<Local> last = ThreadLocal.withInitial(Local::new);

    private static final class Local {
        int x = -1, z = -1;
        char[] cells;
    }

    private EmpireSchematic(int width, int height, int depth, long blocks, int tiles,
                            String[] descriptions, boolean procedural) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.nonAirBlocks = blocks;
        this.blockEntities = tiles;
        this.descriptions = descriptions;
        this.procedural = procedural;
    }

    static EmpireSchematic load() {
        InputStream stream = EmpireSchematic.class.getResourceAsStream(ROOT + "manifest.json");
        if (stream != null) {
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var json = JsonParser.parseReader(reader).getAsJsonObject();
                var palette = json.getAsJsonArray("palette");
                var descriptions = new String[palette.size()];
                for (int i = 0; i < descriptions.length; i++) descriptions[i] = palette.get(i).toString();
                int width = json.get("width").getAsInt(), height = json.get("height").getAsInt(), depth = json.get("depth").getAsInt();
                if (width < 1 || depth < 1 || height < 1 || height > 384 || descriptions.length < 1 || descriptions.length > 65535) {
                    throw new IOException("Invalid empire bounds/palette");
                }
                return new EmpireSchematic(width, height, depth, json.get("nonAirBlocks").getAsLong(),
                        json.get("blockEntities").getAsInt(), descriptions, false);
            } catch (IOException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        String[] palette = {
                "{\"Name\":\"minecraft:air\"}",                                  // 0: air
                "{\"Name\":\"minecraft:deepslate_bricks\"}",                     // 1: citadel primary
                "{\"Name\":\"minecraft:cracked_deepslate_bricks\"}",             // 2: weathered brick
                "{\"Name\":\"minecraft:polished_blackstone_bricks\"}",           // 3: trim / buttress
                "{\"Name\":\"minecraft:stone_bricks\"}",                         // 4: upper gallery
                "{\"Name\":\"minecraft:gilded_blackstone\"}",                    // 5: crown / accent
                "{\"Name\":\"minecraft:obsidian\"}",                             // 6: vault / spire core
                "{\"Name\":\"minecraft:sea_lantern\"}",                          // 7: lighting
                "{\"Name\":\"minecraft:chest\",\"Properties\":{\"facing\":\"south\"}}" // 8: treasury chest
        };
        return new EmpireSchematic(192, 120, 192, 520_000L, 4, palette, true);
    }

    boolean contains(int x, int y, int z) {
        return x >= 0 && x < width && y >= 0 && y < height && z >= 0 && z < depth;
    }

    int index(int x, int y, int z) {
        if (!contains(x, y, z)) return 0;
        int cx = x >> 4, cz = z >> 4;
        var local = last.get();
        if (local.x != cx || local.z != cz || local.cells == null) {
            local.cells = chunk(cx, cz);
            local.x = cx;
            local.z = cz;
        }
        return local.cells[(y * 16 + (z & 15)) * 16 + (x & 15)];
    }

    private synchronized char[] chunk(int x, int z) {
        long key = ((long) x << 32) | (z & 0xffffffffL);
        var cells = chunks.get(key);
        if (cells != null) return cells;
        if (!procedural) {
            InputStream stream = EmpireSchematic.class.getResourceAsStream(ROOT + "blocks-" + x + "-" + z + ".bin.gz");
            if (stream != null) {
                try (var in = new DataInputStream(new GZIPInputStream(stream))) {
                    if (in.readInt() != 0x55454331 || in.readInt() != height) throw new IOException("Invalid empire chunk");
                    cells = new char[height * 256];
                    for (int i = 0; i < cells.length; i++) {
                        cells[i] = in.readChar();
                        if (cells[i] >= descriptions.length) throw new IOException("Invalid empire state index");
                    }
                    chunks.put(key, cells);
                    if (chunks.size() > 64) chunks.remove(chunks.keySet().iterator().next());
                    return cells;
                } catch (IOException e) {
                    throw new IllegalStateException("Cannot load empire chunk " + x + "," + z, e);
                }
            }
        }
        cells = generateProceduralChunk(x, z);
        chunks.put(key, cells);
        if (chunks.size() > 64) chunks.remove(chunks.keySet().iterator().next());
        return cells;
    }

    /** Generates a monumental 192x120x192 fortress citadel deterministically per chunk. */
    private char[] generateProceduralChunk(int chunkX, int chunkZ) {
        char[] cells = new char[height * 256];
        int baseX = chunkX * 16, baseZ = chunkZ * 16;
        int center = 96;
        for (int lz = 0; lz < 16; lz++) {
            int gz = baseZ + lz;
            if (gz >= depth) continue;
            for (int lx = 0; lx < 16; lx++) {
                int gx = baseX + lx;
                if (gx >= width) continue;
                int dx = Math.abs(gx - center), dz = Math.abs(gz - center);
                int maxD = Math.max(dx, dz);
                // Citadel foundation slab spans y=0..68 within box radius 88
                if (maxD <= 88) {
                    for (int y = 0; y <= 68; y++) {
                        char mat = y == 68 ? (char) 3 : ((gx + gz + y) % 9 == 0 ? (char) 2 : (char) 1);
                        cells[(y * 16 + lz) * 16 + lx] = mat;
                    }
                }
                // Outer bastion curtain walls (radius 74..78, height up to 92) & corner towers
                boolean outerWall = maxD >= 74 && maxD <= 78;
                boolean cornerTower = dx >= 68 && dz >= 68 && dx <= 84 && dz <= 84;
                boolean gate = (dx <= 5 || dz <= 5);
                if (cornerTower) {
                    for (int y = 69; y <= 104; y++) {
                        boolean interior = dx >= 71 && dx <= 81 && dz >= 71 && dz <= 81 && y < 102;
                        if (!interior) {
                            cells[(y * 16 + lz) * 16 + lx] = (y == 104 && ((gx + gz) & 1) == 0) ? (char) 5 : (char) 3;
                        }
                    }
                } else if (outerWall && !gate) {
                    for (int y = 69; y <= 90; y++) {
                        if (y == 90 && ((gx + gz) & 1) == 0 && maxD != 76) continue;
                        cells[(y * 16 + lz) * 16 + lx] = (y == 90 || y == 79) ? (char) 3 : (char) 1;
                    }
                }
                // Inner Keep & Citadel Spire (radius <= 28)
                if (maxD <= 28) {
                    boolean keepWall = maxD >= 24;
                    for (int y = 69; y <= 108; y++) {
                        if (keepWall && !(gate && y <= 76)) {
                            cells[(y * 16 + lz) * 16 + lx] = y > 92 ? (char) 4 : (y % 6 == 0 ? (char) 5 : (char) 3);
                        } else if (!keepWall && y == 108) {
                            cells[(y * 16 + lz) * 16 + lx] = maxD <= 10 ? (char) 6 : (char) 1;
                        }
                    }
                    if (maxD <= 6) {
                        for (int y = 109; y <= 118; y++) {
                            cells[(y * 16 + lz) * 16 + lx] = (y == 114 || y == 118) ? (char) 7 : (char) 6;
                        }
                    }
                }
                // Courtyard lighting & keep treasury chests
                if (maxD == 48 && ((gx % 16 == 0) || (gz % 16 == 0))) {
                    cells[(69 * 16 + lz) * 16 + lx] = 7;
                }
            }
        }
        if (chunkX == 6 && chunkZ == 6) {
            // Keep treasury chests inside keep hall
            cells[(69 * 16 + (96 & 15)) * 16 + (92 & 15)] = 8;
            cells[(69 * 16 + (96 & 15)) * 16 + (100 & 15)] = 8;
            cells[(69 * 16 + (92 & 15)) * 16 + (96 & 15)] = 8;
            cells[(69 * 16 + (100 & 15)) * 16 + (96 & 15)] = 8;
        }
        return cells;
    }

    int material(int x, int y, int z) {
        return index(x, y, z) == 0 ? 0 : 47;
    }

    long countBlocks() {
        long count = 0;
        for (int cz = 0; cz < (depth + 15) / 16; cz++) {
            for (int cx = 0; cx < (width + 15) / 16; cx++) {
                char[] cells = chunk(cx, cz);
                int w = Math.min(16, width - cx * 16), d = Math.min(16, depth - cz * 16);
                for (int y = 0; y < height; y++) {
                    for (int z = 0; z < d; z++) {
                        for (int x = 0; x < w; x++) {
                            if (cells[(y * 16 + z) * 16 + x] != 0) count++;
                        }
                    }
                }
            }
        }
        return count;
    }

    BlockState state(int x, int y, int z) {
        return states()[index(x, y, z)];
    }

    private BlockState[] states() {
        if (states != null) return states;
        synchronized (this) {
            if (states != null) return states;
            var result = new BlockState[descriptions.length];
            for (int i = 0; i < result.length; i++) {
                result[i] = FarlandsChunkTemplate.parseState(descriptions[i]);
                String name = JsonParser.parseString(descriptions[i]).getAsJsonObject().get("Name").getAsString();
                if (result[i].isAir() && !name.equals("minecraft:air") && !name.equals("minecraft:cave_air") && !name.equals("minecraft:void_air")) {
                    throw new IllegalStateException("Unknown empire block: " + descriptions[i]);
                }
            }
            states = result;
            return result;
        }
    }

    List<CompoundTag> tiles(int x, int z) {
        if (!procedural) {
            var input = EmpireSchematic.class.getResourceAsStream(ROOT + "tiles-" + x + "-" + z + ".snbt.gz");
            if (input != null) {
                try (var reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(input), StandardCharsets.UTF_8))) {
                    var result = new ArrayList<CompoundTag>();
                    for (String line; (line = reader.readLine()) != null; ) {
                        result.add(TagParser.parseCompoundFully(line));
                    }
                    return result;
                } catch (Exception e) {
                    throw new IllegalStateException("Cannot read empire block entities", e);
                }
            }
        }
        if (x == 6 && z == 6) {
            int[][] coords = {{92, 69, 96}, {100, 69, 96}, {96, 69, 92}, {96, 69, 100}};
            var result = new ArrayList<CompoundTag>(coords.length);
            for (int i = 0; i < coords.length; i++) {
                var n = new CompoundTag();
                n.putString("id", "minecraft:chest");
                n.putInt("x", coords[i][0]);
                n.putInt("y", coords[i][1]);
                n.putInt("z", coords[i][2]);
                n.putString("LootTable", "minecraft:chests/bastion_treasure");
                n.putLong("LootTableSeed", 0x454D50495245L + i * 31L);
                result.add(n);
            }
            return result;
        }
        return List.of();
    }
}
