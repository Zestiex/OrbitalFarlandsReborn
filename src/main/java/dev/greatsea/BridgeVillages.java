package dev.greatsea;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Original bridge-village blocks, with procedural bridge-suspended cottages and bed entities when omitted. */
final class BridgeVillages {
    private BridgeVillages() {}

    private static final class Reference {
        final int[] offsets = new int[1024 * 1024 + 1];
        final byte[] runs;
        final String[] descriptions;
        final boolean[] beds;
        volatile BlockState[][] transformed;

        Reference() {
            InputStream stream = BridgeVillages.class.getResourceAsStream("/assets/unstableterrain/samples/bridge-villages.volume.gz");
            if (stream != null) {
                try (var in = new DataInputStream(new GZIPInputStream(stream))) {
                    if (in.readInt() != 0x55564c31 || in.readInt() != 1024 || in.readInt() != 1024 ||
                            in.readInt() != -64 || in.readInt() != 64) {
                        throw new IOException("Bad bridge village dimensions");
                    }
                    int count = in.readInt();
                    if (count < 1 || count > 65535) throw new IOException("Bad village palette");
                    descriptions = new String[count];
                    beds = new boolean[count];
                    for (int i = 0; i < count; i++) {
                        int n = in.readInt();
                        if (n < 1 || n > 8192) throw new IOException("Bad village state");
                        descriptions[i] = new String(in.readNBytes(n), StandardCharsets.UTF_8);
                        beds[i] = descriptions[i].contains("_bed\"");
                    }
                    var bytes = new ByteArrayOutputStream();
                    var out = new DataOutputStream(bytes);
                    for (int c = 0; c < 1024 * 1024; c++) {
                        offsets[c] = bytes.size();
                        int n = in.readUnsignedByte(), previous = 0;
                        for (int j = 0; j < n; j++) {
                            int end = in.readUnsignedShort(), id = in.readUnsignedShort();
                            if (end <= previous || end > 64 || id >= count) throw new IOException("Bad village run");
                            out.writeShort(end);
                            out.writeShort(id);
                            previous = end;
                        }
                        if (previous != 64) throw new IOException("Incomplete village column");
                    }
                    offsets[1024 * 1024] = bytes.size();
                    runs = bytes.toByteArray();
                    return;
                } catch (IOException e) {
                    throw new ExceptionInInitializerError(e);
                }
            }
            // Procedural 1024x1024x64 timber bridge-side houses seated along Y = -13..-6 (idx 51..58)
            descriptions = new String[]{
                    "{\"Name\":\"minecraft:air\"}",
                    "{\"Name\":\"minecraft:spruce_planks\"}",
                    "{\"Name\":\"minecraft:oak_planks\"}",
                    "{\"Name\":\"minecraft:oak_log\"}",
                    "{\"Name\":\"minecraft:cobblestone\"}",
                    "{\"Name\":\"minecraft:glass_pane\"}",
                    "{\"Name\":\"minecraft:red_bed\",\"Properties\":{\"facing\":\"north\",\"part\":\"head\"}}",
                    "{\"Name\":\"minecraft:red_bed\",\"Properties\":{\"facing\":\"north\",\"part\":\"foot\"}}",
                    "{\"Name\":\"minecraft:lantern\"}"
            };
            beds = new boolean[]{false, false, false, false, false, false, true, true, false};
            var bytes = new ByteArrayOutputStream(1024 * 1024 * 5);
            try {
                var out = new DataOutputStream(bytes);
                for (int cz = 0; cz < 1024; cz++) {
                    int bz = cz - SpokelandsBridges.SOURCE_Z + SpokelandsBridges.SOURCE_Z; // same grid
                    boolean villageZBand = Math.abs(Math.floorMod(cz + 128, 256) - 128) <= 9 &&
                            Math.abs(Math.floorMod(cz + 128, 256) - 128) >= 4;
                    int houseLocalZ = Math.floorMod(cz, 256) - 128;
                    for (int cx = 0; cx < 1024; cx++) {
                        int col = cz * 1024 + cx;
                        offsets[col] = bytes.size();
                        int cellX = Math.floorMod(cx, 128);
                        boolean inCottage = villageZBand && cellX >= 58 && cellX <= 66;
                        if (!inCottage) {
                            out.writeShort(64);
                            out.writeShort(0);
                            continue;
                        }
                        int localX = cellX - 58; // 0..8
                        int localZ = Math.abs(Math.floorMod(cz + 128, 256) - 128) - 4; // 0..5
                        boolean wall = localX == 0 || localX == 8 || localZ == 0 || localZ == 5;
                        boolean corner = (localX == 0 || localX == 8) && (localZ == 0 || localZ == 5);
                        boolean doorway = localZ == 0 && localX == 4;
                        boolean window = wall && !corner && !doorway && ((localX == 2 || localX == 6) || (localZ == 2 || localZ == 3));
                        out.writeShort(50);
                        out.writeShort(0);
                        // Floor deck at idx 50 (world Y = -14)
                        out.writeShort(51);
                        out.writeShort(4);
                        // Interior / walls idx 51..54
                        if (wall) {
                            if (corner) {
                                out.writeShort(55);
                                out.writeShort(3);
                            } else if (doorway) {
                                out.writeShort(53);
                                out.writeShort(0);
                                out.writeShort(55);
                                out.writeShort(2);
                            } else if (window) {
                                out.writeShort(52);
                                out.writeShort(2);
                                out.writeShort(53);
                                out.writeShort(5);
                                out.writeShort(55);
                                out.writeShort(2);
                            } else {
                                out.writeShort(55);
                                out.writeShort(2);
                            }
                        } else if (localX == 2 && localZ == 2) {
                            out.writeShort(52);
                            out.writeShort(6);
                            out.writeShort(55);
                            out.writeShort(0);
                        } else if (localX == 2 && localZ == 3) {
                            out.writeShort(52);
                            out.writeShort(7);
                            out.writeShort(55);
                            out.writeShort(0);
                        } else if (localX == 4 && localZ == 3) {
                            out.writeShort(54);
                            out.writeShort(0);
                            out.writeShort(55);
                            out.writeShort(8);
                        } else {
                            out.writeShort(55);
                            out.writeShort(0);
                        }
                        // Roof idx 55..56
                        out.writeShort(57);
                        out.writeShort(1);
                        out.writeShort(64);
                        out.writeShort(0);
                    }
                }
                offsets[1024 * 1024] = bytes.size();
                runs = bytes.toByteArray();
            } catch (IOException e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        BlockState[][] states() {
            if (transformed != null) return transformed;
            synchronized (this) {
                if (transformed != null) return transformed;
                BlockState[][] result = new BlockState[8][descriptions.length];
                for (int i = 0; i < descriptions.length; i++) {
                    var raw = FarlandsChunkTemplate.parseState(descriptions[i]);
                    for (int v = 0; v < 8; v++) {
                        var s = raw;
                        if ((v & 1) != 0) s = s.mirror(Mirror.FRONT_BACK);
                        if ((v & 2) != 0) s = s.mirror(Mirror.LEFT_RIGHT);
                        result[v][i] = (v & 4) != 0 ? s.rotate(Rotation.CLOCKWISE_90) : s.mirror(Mirror.LEFT_RIGHT);
                    }
                }
                transformed = result;
                return result;
            }
        }

        int u16(int at) {
            return (runs[at] & 255) * 256 + (runs[at + 1] & 255);
        }
    }

    private static final class Holder {
        static final Reference DATA = new Reference();
    }

    static int fill(byte[] blocks, int depth, int tangent) {
        var ref = Holder.DATA;
        int column = column(depth, tangent), previous = 0, top = -65;
        for (int i = ref.offsets[column]; i < ref.offsets[column + 1]; i += 4) {
            int end = ref.u16(i), id = ref.u16(i + 2);
            if (id != 0) {
                Arrays.fill(blocks, previous, end, (byte) SpokelandsTerrain.BRIDGE_VILLAGE);
                top = end - 65;
            }
            previous = end;
        }
        return top;
    }

    private static int column(int depth, int tangent) {
        return (SpokelandsBridges.sourceZ(depth) - SpokelandsBridges.SOURCE_Z) * 1024 +
                SpokelandsBridges.sourceX(tangent) - SpokelandsBridges.SOURCE_X;
    }

    static String description(int depth, int tangent, int y) {
        return Holder.DATA.descriptions[index(depth, tangent, y)];
    }

    private static int index(int depth, int tangent, int y) {
        if (y < -64 || y >= 0) return 0;
        var ref = Holder.DATA;
        int column = column(depth, tangent), q = y + 64;
        for (int i = ref.offsets[column]; i < ref.offsets[column + 1]; i += 4) {
            if (q < ref.u16(i)) return ref.u16(i + 2);
        }
        return 0;
    }

    static BlockState state(int x, int y, int z) {
        var p = FarlandsWorld.project(x, z);
        int v = 0;
        if (Math.floorMod(p.tangent() - SpokelandsBridges.SOURCE_X, 2048) >= 1024) v |= 1;
        if (Math.floorMod(p.depth() - SpokelandsTerrain.start(SpokelandsTerrain.Region.BRIDGES), 2048) >= 1024) v |= 2;
        if (Math.abs((long) x) >= Math.abs((long) z)) v |= 4;
        return Holder.DATA.states()[v][index(p.depth(), p.tangent(), y)];
    }

    /** Bed renderers require their block entities in the generated chunk packet. */
    static void populate(ChunkAccess chunk) {
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        if (!SpokelandsTerrain.contains(sx + 8, sz + 8) ||
                SpokelandsTerrain.region(sx + 8, sz + 8) != SpokelandsTerrain.Region.BRIDGES) {
            return;
        }
        var ref = Holder.DATA;
        for (int z = sz; z < sz + 16; z++) {
            for (int x = sx; x < sx + 16; x++) {
                if (!SpokelandsTerrain.contains(x, z) ||
                        SpokelandsTerrain.region(x, z) != SpokelandsTerrain.Region.BRIDGES) {
                    continue;
                }
                var p = FarlandsWorld.project(x, z);
                int column = column(p.depth(), p.tangent()), previous = 0;
                for (int i = ref.offsets[column]; i < ref.offsets[column + 1]; i += 4) {
                    int end = ref.u16(i), id = ref.u16(i + 2);
                    if (ref.beds[id]) {
                        for (int y = previous - 64; y < end - 64; y++) {
                            var n = new CompoundTag();
                            n.putString("id", "minecraft:bed");
                            n.putInt("x", x);
                            n.putInt("y", y);
                            n.putInt("z", z);
                            chunk.setBlockEntityNbt(n);
                        }
                    }
                    previous = end;
                }
            }
        }
    }
}
