package dev.greatsea;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** Dripstone bridge terrain across the deep chasm (procedural RLE fallback when binary omitted). */
final class SpokelandsBridges {
    private SpokelandsBridges() {}

    static final int SOURCE_X = -256, SOURCE_Z = 12580480;

    private static final class Reference {
        final int width, depth, bottom, height;
        final int[] offsets;
        final byte[] runs;

        Reference() {
            InputStream stream = SpokelandsBridges.class.getResourceAsStream("/assets/unstableterrain/samples/bridges.volume.gz");
            if (stream != null) {
                try (var in = new DataInputStream(new GZIPInputStream(stream))) {
                    if (in.readInt() != 0x55425231) throw new IOException("Bad bridge reference");
                    width = in.readInt();
                    depth = in.readInt();
                    bottom = in.readInt();
                    height = in.readInt();
                    if (width != 1024 || depth != 1024 || bottom != -64 || height != 192) {
                        throw new IOException("Unexpected bridge sample dimensions");
                    }
                    offsets = new int[width * depth + 1];
                    var bytes = new ByteArrayOutputStream();
                    for (int i = 0; i < width * depth; i++) {
                        offsets[i] = bytes.size();
                        int n = in.readUnsignedByte(), last = 0;
                        for (int j = 0; j < n; j++) {
                            int end = in.readUnsignedByte(), material = in.readUnsignedByte();
                            if (end <= last || end > height || !(material == 0 || material == 1 || material == 60 || material >= 68 && material <= 82)) {
                                throw new IOException("Bad bridge run");
                            }
                            bytes.write(end);
                            bytes.write(material);
                            last = end;
                        }
                        if (last != height) throw new IOException("Incomplete bridge column");
                    }
                    offsets[width * depth] = bytes.size();
                    runs = bytes.toByteArray();
                    return;
                } catch (IOException e) {
                    throw new ExceptionInInitializerError(e);
                }
            }
            // Generate 1024x1024x192 chasm, mossy floor/ceiling, pointed dripstone, and timber bridges in compact RLE
            width = 1024;
            depth = 1024;
            bottom = -64;
            height = 192;
            offsets = new int[width * depth + 1];
            var bytes = new ByteArrayOutputStream(width * depth * 8);
            for (int z = 0; z < depth; z++) {
                double bz = (z - 512) / 512.0;
                for (int x = 0; x < width; x++) {
                    offsets[z * width + x] = bytes.size();
                    double floorN = SeaTerrain.noise(15101L, x, z, 96) + 0.4 * SeaTerrain.noise(15102L, x, z, 28);
                    int floorY = 18 + (int) Math.round(14 * floorN); // -46 .. -14 in world Y
                    int ceilStart = 138 + (int) Math.round(18 * SeaTerrain.noise(15103L, x, z, 110)); // +74 .. +110

                    // Main timber suspension bridge spans every 256 in Z across all X, at world Y = -14 (idx 50)
                    int bridgeBand = Math.floorMod(z + 128, 256) - 128;
                    int archLift = (int) Math.round(6.0 * Math.cos(bz * Math.PI * 0.5));
                    int bridgeY = 50 + archLift;
                    boolean onBridge = Math.abs(bridgeBand) <= 3;
                    boolean bridgeRail = Math.abs(bridgeBand) == 3 && ((x & 3) == 0);
                    boolean mossFloor = SeaTerrain.noise(15104L, x, z, 20) > 0.12;

                    // Optional stalagmite / stalactite
                    int stalagmiteH = ((x * 37 + z * 19) & 31) == 0 ? 3 : 0;
                    int stalactiteH = ((x * 29 + z * 43) & 31) == 0 ? 3 : 0;

                    int cursor = 0;
                    cursor = writeRun(bytes, cursor, Math.min(floorY, height), 1);
                    if (mossFloor && floorY + 1 < height) {
                        cursor = writeRun(bytes, cursor, floorY + 1, 60);
                    }
                    if (stalagmiteH > 0 && floorY + 1 + stalagmiteH < bridgeY - 2) {
                        for (int s = 0; s < stalagmiteH; s++) {
                            int mat = (s == stalagmiteH - 1) ? 72 : (s == 0 ? 76 : 75);
                            cursor = writeRun(bytes, cursor, cursor + 1, mat);
                        }
                    }
                    if (onBridge && bridgeY > cursor && bridgeY + 2 < ceilStart - stalactiteH) {
                        cursor = writeRun(bytes, cursor, bridgeY - 1, 0);
                        cursor = writeRun(bytes, cursor, bridgeY, 69);
                        cursor = writeRun(bytes, cursor, bridgeY + 1, Math.abs(bridgeBand) == 2 ? 82 : 68);
                        if (bridgeRail) {
                            cursor = writeRun(bytes, cursor, bridgeY + 2, 70);
                        }
                    }
                    int roofAirEnd = ceilStart - stalactiteH;
                    if (roofAirEnd > cursor) {
                        cursor = writeRun(bytes, cursor, roofAirEnd, 0);
                    }
                    if (stalactiteH > 0) {
                        for (int s = 0; s < stalactiteH && cursor < height; s++) {
                            int mat = (s == 0) ? 77 : (s == stalactiteH - 1 ? 81 : 80);
                            cursor = writeRun(bytes, cursor, cursor + 1, mat);
                        }
                    }
                    if (cursor < height) {
                        writeRun(bytes, cursor, height, 1);
                    }
                }
            }
            offsets[width * depth] = bytes.size();
            runs = bytes.toByteArray();
        }

        private static int writeRun(ByteArrayOutputStream out, int cur, int end, int mat) {
            if (end <= cur) return cur;
            out.write(end);
            out.write(mat);
            return end;
        }
    }

    private static final class Holder {
        static final Reference DATA = new Reference();
    }

    static int fold(int value, int size) {
        int q = Math.floorMod(value, 2 * size);
        return q < size ? q : 2 * size - 1 - q;
    }

    static int sourceX(int tangent) {
        return SOURCE_X + fold(tangent - SOURCE_X, 1024);
    }

    static int sourceZ(int depth) {
        return SOURCE_Z + fold(depth - SpokelandsTerrain.start(SpokelandsTerrain.Region.BRIDGES), 1024);
    }

    static int fill(byte[] blocks, byte[] directions, long seed, double a, double b, boolean west) {
        int top = fillTerrain(blocks, directions, seed, a, b, west);
        return Math.max(top, BridgeVillages.fill(blocks, (int) Math.floor(a), (int) Math.floor(b)));
    }

    static int fillTerrain(byte[] blocks, byte[] directions, long seed, double a, double b, boolean west) {
        Arrays.fill(blocks, (byte) 0);
        Arrays.fill(directions, (byte) 0);
        var ref = Holder.DATA;
        int x = fold((int) Math.floor(b) - SOURCE_X, ref.width);
        int z = fold((int) Math.floor(a) - SpokelandsTerrain.start(SpokelandsTerrain.Region.BRIDGES), ref.depth);
        int column = z * ref.width + x, previous = 0, top = -65;
        for (int i = ref.offsets[column]; i < ref.offsets[column + 1]; i += 2) {
            int end = ref.runs[i] & 255;
            byte material = ref.runs[i + 1];
            Arrays.fill(blocks, previous, end, material);
            if (material != 0) top = ref.bottom + end - 1;
            previous = end;
        }
        return top;
    }
}
