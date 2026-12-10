package dev.greatsea;

import com.google.gson.JsonParser;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

/** Procedural / sampled Spokelands heightfields, winding ribbons, river rocks, and luminous trees. */
final class TerrainSamples138 {
    private TerrainSamples138() {}

    private static DataInputStream open(String name) throws IOException {
        InputStream stream = TerrainSamples138.class.getResourceAsStream("/assets/unstableterrain/samples/" + name);
        if (stream == null) return null;
        return new DataInputStream(new GZIPInputStream(stream));
    }

    private record Height(int width, int depth, short[] cells) {
        static Height loadOrGenerate(String name) {
            try (var in = open(name + ".height.gz")) {
                if (in != null) {
                    if (in.readInt() != 0x55484d31) throw new IOException("Height sample header");
                    int w = in.readInt(), d = in.readInt();
                    short[] a = new short[w * d];
                    for (int i = 0; i < a.length; i++) a[i] = in.readShort();
                    return new Height(w, d, a);
                }
            } catch (IOException e) {
                throw new IllegalStateException(name, e);
            }
            return switch (name) {
                case "cherry" -> proceduralCherry();
                case "dunes" -> proceduralDunes();
                case "sculk-relief" -> proceduralSculkRelief();
                case "warped-mud" -> proceduralWarpedMud();
                default -> throw new IllegalStateException("Unknown height sample: " + name);
            };
        }

        private static Height proceduralCherry() {
            int w = 256, d = 256;
            short[] a = new short[w * d];
            for (int z = 0; z < d; z++) {
                for (int x = 0; x < w; x++) {
                    double n1 = SeaTerrain.noise(13811L, x, z, 64);
                    double n2 = SeaTerrain.noise(13812L, x, z, 22);
                    double terrace = Math.round((4.0 + 3.0 * n1 + 1.1 * n2)) * 4.0;
                    double raw = 66 + 22 * n1 + 7 * n2 + 0.45 * terrace;
                    a[z * w + x] = (short) Math.max(46, Math.min(132, Math.round(raw)));
                }
            }
            return new Height(w, d, a);
        }

        private static Height proceduralDunes() {
            int w = 256, d = 256;
            short[] a = new short[w * d];
            for (int z = 0; z < d; z++) {
                for (int x = 0; x < w; x++) {
                    double u = x * 0.8 + z * 0.6, v = z * 0.8 - x * 0.6;
                    double ridge = 1.0 - Math.sqrt(Math.pow(SeaTerrain.noise(13911L, u, v, 58), 2) + 0.02);
                    double sub = 1.0 - Math.sqrt(Math.pow(SeaTerrain.noise(13912L, u * 0.6 - v * 0.4, v, 30), 2) + 0.02);
                    double swell = SeaTerrain.smooth((SeaTerrain.noise(13913L, x, z, 96) + 0.38) / 0.76);
                    double raw = 18.0 + 44.0 * swell + 82.0 * ridge * (0.45 + 0.55 * swell) + 34.0 * sub;
                    a[z * w + x] = (short) Math.max(3, Math.min(177, Math.round(raw)));
                }
            }
            return new Height(w, d, a);
        }

        private static Height proceduralSculkRelief() {
            int w = 256, d = 256;
            short[] a = new short[w * d];
            for (int z = 0; z < d; z++) {
                for (int x = 0; x < w; x++) {
                    double h = 10 + 10 * SeaTerrain.noise(14011L, x, z, 44) + 4 * SeaTerrain.noise(14012L, x, z, 15);
                    a[z * w + x] = (short) Math.max(0, Math.min(28, Math.round(h)));
                }
            }
            return new Height(w, d, a);
        }

        private static Height proceduralWarpedMud() {
            int w = 256, d = 256;
            short[] a = new short[w * d];
            for (int z = 0; z < d; z++) {
                for (int x = 0; x < w; x++) {
                    double patch = SeaTerrain.noise(14111L, x, z, 28) + 0.4 * SeaTerrain.noise(14112L, x, z, 9);
                    a[z * w + x] = (short) (patch > 0.08 ? 1 : 0);
                }
            }
            return new Height(w, d, a);
        }

        int at(int x, int z) {
            return cells[mirror(z, depth) * width + mirror(x, width)];
        }

        int sample(long seed, int x, int z) {
            double u = x + 6 * SeaTerrain.noise(seed + 13801, x, z, 530);
            double v = z + 6 * SeaTerrain.noise(seed + 13802, x, z, 470);
            int dx = (int) (SeaTerrain.hash(seed, 138, 1) & 255), dz = (int) (SeaTerrain.hash(seed, 138, 2) & 255);
            return at((int) Math.floor(u) + dx, (int) Math.floor(v) + dz);
        }
    }

    private static final class Cherry { static final Height DATA = Height.loadOrGenerate("cherry"); }
    private static final class Dunes { static final Height DATA = Height.loadOrGenerate("dunes"); }

    private static int mirror(int n, int size) {
        int t = Math.floorMod(n, 2 * size - 2);
        return t < size ? t : 2 * size - 2 - t;
    }

    static int cherryHeight(long seed, int depth, int tangent) {
        int h = Cherry.DATA.sample(seed, depth, tangent);
        return h + (int) Math.round(Math.max(0, h - 50) * .30);
    }

    static int dunesHeight(long seed, int depth, int tangent) {
        double u = depth / 1.75 + 25 * SeaTerrain.noise(seed + 13901, depth, tangent, 800) +
                7 * SeaTerrain.noise(seed + 13902, depth, tangent, 240);
        double v = tangent / 1.75 + 25 * SeaTerrain.noise(seed + 13903, depth, tangent, 760) +
                7 * SeaTerrain.noise(seed + 13904, depth, tangent, 220);
        u += (int) (SeaTerrain.hash(seed, 139, 1) & 511);
        v += (int) (SeaTerrain.hash(seed, 139, 2) & 511);
        int x = (int) Math.floor(u), z = (int) Math.floor(v);
        double tx = u - x, tz = v - z;
        double near = SeaTerrain.lerp(Dunes.DATA.at(x, z), Dunes.DATA.at(x + 1, z), tx);
        double far = SeaTerrain.lerp(Dunes.DATA.at(x, z + 1), Dunes.DATA.at(x + 1, z + 1), tx);
        return duneElevation(SeaTerrain.lerp(near, far, tz));
    }

    private static final double[] DUNE_SOURCE = {3, 29, 51, 68, 86, 103, 113, 130, 177};
    private static final double[] DUNE_WORLD = {31, 71, 117, 151, 189, 223, 243, 284, 317};

    static int duneElevation(double height) {
        if (height <= DUNE_SOURCE[0]) return 31;
        for (int i = 1; i < DUNE_SOURCE.length; i++) {
            if (height <= DUNE_SOURCE[i]) {
                double t = (height - DUNE_SOURCE[i - 1]) / (DUNE_SOURCE[i] - DUNE_SOURCE[i - 1]);
                double dx = DUNE_SOURCE[i] - DUNE_SOURCE[i - 1], dy = DUNE_WORLD[i] - DUNE_WORLD[i - 1];
                double left = i == 1 ? dy / dx : (DUNE_WORLD[i] - DUNE_WORLD[i - 2]) / (DUNE_SOURCE[i] - DUNE_SOURCE[i - 2]);
                double right = i == DUNE_SOURCE.length - 1 ? dy / dx : (DUNE_WORLD[i + 1] - DUNE_WORLD[i - 1]) / (DUNE_SOURCE[i + 1] - DUNE_SOURCE[i - 1]);
                left = Math.min(left, 3 * dy / dx);
                right = Math.min(right, 3 * dy / dx);
                return Math.max(31, Math.min(317, (int) Math.round(
                        (2 * t * t * t - 3 * t * t + 1) * DUNE_WORLD[i - 1] +
                        (t * t * t - 2 * t * t + t) * dx * left +
                        (-2 * t * t * t + 3 * t * t) * DUNE_WORLD[i] +
                        (t * t * t - t * t) * dx * right)));
            }
        }
        return 317;
    }

    private static final class CherryColumn {
        long seed;
        int depth, tangent, top, lowestNeighbour, slope;
        boolean valid;
    }

    private static final ThreadLocal<CherryColumn> CHERRY_COLUMN = ThreadLocal.withInitial(CherryColumn::new);

    static int cherryMaterial(long seed, int depth, int y, int tangent) {
        var c = CHERRY_COLUMN.get();
        if (!c.valid || c.seed != seed || c.depth != depth || c.tangent != tangent) {
            c.valid = true;
            c.seed = seed;
            c.depth = depth;
            c.tangent = tangent;
            c.top = cherryHeight(seed, depth, tangent);
            int east = cherryHeight(seed, depth + 1, tangent), west = cherryHeight(seed, depth - 1, tangent);
            int south = cherryHeight(seed, depth, tangent + 1), north = cherryHeight(seed, depth, tangent - 1);
            c.lowestNeighbour = Math.min(Math.min(east, west), Math.min(south, north));
            c.slope = Math.max(Math.abs(east - west), Math.abs(south - north));
        }
        if (y > c.top || y < -64) return 0;
        boolean rock = c.slope > 3 || c.lowestNeighbour < c.top;
        if (y == c.top) return rock ? 1 : 4;
        if (y >= c.top - 2 && !rock && y <= c.lowestNeighbour) return 3;
        return y < 0 ? 2 : 1;
    }

    private record Winding(int width, int depth, int height, byte[] cells) {
        static Winding loadOrGenerate() {
            try (var in = open("winding.volume.gz")) {
                if (in != null) {
                    if (in.readInt() != 0x55574e31) throw new IOException("Winding sample header");
                    int w = in.readInt(), d = in.readInt(), h = in.readInt();
                    return new Winding(w, d, h, in.readNBytes(w * d * h));
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            int w = 96, d = 96, h = 110;
            byte[] cells = new byte[w * d * h];
            for (int z = 0; z < d; z++) {
                for (int x = 0; x < w; x++) {
                    double n = SeaTerrain.noise(14201L, x, z, 28) + 0.35 * SeaTerrain.noise(14202L, x, z, 11);
                    for (int band = 0; band < 3; band++) {
                        double center = 14 + band * 34 + 9 * SeaTerrain.noise(14210L + band, x, z, 26);
                        double mask = SeaTerrain.noise(14220L + band, x, z, 20) + 0.3 * n;
                        if (mask < -0.15) continue;
                        int halfThick = 2 + (int) Math.round(3 * Math.max(0, mask));
                        for (int y = (int) Math.round(center - halfThick); y <= (int) Math.round(center + halfThick); y++) {
                            if (y >= 0 && y < h) cells[(z * w + x) * h + y] = 1;
                        }
                    }
                }
            }
            return new Winding(w, d, h, cells);
        }
    }

    private static final class Ribbons { static final Winding DATA = Winding.loadOrGenerate(); }

    static boolean windingSolid(long seed, int depth, int y, int tangent) {
        var a = Ribbons.DATA;
        int x = mirror(depth + (int) (SeaTerrain.hash(seed, 138, 3) & 127), a.width);
        int z = mirror(tangent + (int) (SeaTerrain.hash(seed, 138, 4) & 127), a.depth);
        return a.cells[(z * a.width + x) * a.height + Math.floorMod(y, a.height)] != 0;
    }

    private static final class Relief { static final Height DATA = Height.loadOrGenerate("sculk-relief"); }

    static int sculkRelief(long seed, int a, int b) {
        return Relief.DATA.sample(seed, a, b);
    }

    private static final class MudGround { static final Height DATA = Height.loadOrGenerate("warped-mud"); }

    static boolean warpedMud(long seed, int depth, int tangent) {
        return MudGround.DATA.at(depth + (int) (SeaTerrain.hash(seed, 140, 1) & 255),
                tangent + (int) (SeaTerrain.hash(seed, 140, 2) & 255)) != 0;
    }

    private static final class RiverRocks {
        static final int[][][] DATA = loadOrGenerate();

        static int[][][] loadOrGenerate() {
            InputStream stream = TerrainSamples138.class.getResourceAsStream("/assets/unstableterrain/samples/river-rocks.json.gz");
            if (stream != null) {
                try (var in = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
                    var rocks = JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("rocks");
                    int[][][] result = new int[rocks.size()][][];
                    for (int i = 0; i < result.length; i++) {
                        var voxels = rocks.get(i).getAsJsonObject().getAsJsonArray("voxels");
                        result[i] = new int[voxels.size()][3];
                        for (int j = 0; j < voxels.size(); j++) {
                            for (int k = 0; k < 3; k++) result[i][j][k] = voxels.get(j).getAsJsonArray().get(k).getAsInt();
                        }
                    }
                    return result;
                } catch (IOException e) {
                    throw new IllegalStateException("Original riverbank rocks", e);
                }
            }
            int[][][] rocks = new int[8][][];
            for (int r = 0; r < rocks.length; r++) {
                var list = new java.util.ArrayList<int[]>();
                int radX = 2 + (r & 1), radZ = 2 + ((r >> 1) & 1), hMax = 2 + ((r >> 2) & 1);
                for (int dx = -radX; dx <= radX; dx++) {
                    for (int dz = -radZ; dz <= radZ; dz++) {
                        double dist = Math.hypot(dx / (double) radX, dz / (double) radZ);
                        if (dist > 1.05) continue;
                        int colH = (int) Math.round(hMax * (1.0 - dist * 0.65));
                        for (int dy = 0; dy <= colH; dy++) list.add(new int[]{dx, dy, dz});
                    }
                }
                rocks[r] = list.toArray(int[][]::new);
            }
            return rocks;
        }
    }

    static int[][] riverRock(long hash) {
        return RiverRocks.DATA[(int) Long.remainderUnsigned(hash, RiverRocks.DATA.length)];
    }

    static final class Tree {
        final int width, depth, height, cx, cz;
        final byte[] cells;

        Tree(int w, int d, int h, int x, int z, byte[] a) {
            width = w;
            depth = d;
            height = h;
            cx = x;
            cz = z;
            cells = a;
        }

        int at(int x, int y, int z) {
            return x < 0 || x >= width || z < 0 || z >= depth || y < 0 || y >= height
                    ? 0 : cells[(z * width + x) * height + y];
        }

        static Tree loadOrGenerate(int id) {
            try (var in = open("warped-tree-" + id + ".volume.gz")) {
                if (in != null) {
                    if (in.readInt() != 0x55545231) throw new IOException("Tree sample header");
                    int w = in.readInt(), d = in.readInt(), h = in.readInt(), x = in.readInt(), z = in.readInt();
                    return new Tree(w, d, h, x, z, in.readNBytes(w * d * h));
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            return generateLuminousTree(id);
        }

        /** Procedural colossal luminous warped-hyphae/sculk/glass tree compatible with SpokelandsDecoration.luminous(). */
        private static Tree generateLuminousTree(int id) {
            int w = 29, d = 29, h = 36, cx = 14, cz = 14;
            byte[] cells = new byte[w * d * h];
            int trunkTop = 22 + id * 4;
            // Ground roots (kind 15) + main hyphae trunk (kind 3) + glowing vein core (6 backed by 7)
            for (int y = 0; y <= trunkTop; y++) {
                int r = y <= 3 ? 2 : 1;
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (dx * dx + dz * dz > r * r + (y == 0 ? 2 : 0)) continue;
                        byte kind = (y <= 1 && Math.abs(dx) + Math.abs(dz) > 1) ? (byte) 15
                                : (dx == 0 && dz == 0 && (y % 4 == 0)) ? (byte) 7
                                : (Math.abs(dx) + Math.abs(dz) == 1 && y % 4 == 0) ? (byte) 6 : (byte) 3;
                        set(cells, w, d, h, cx + dx, y, cz + dz, kind);
                    }
                }
            }
            // Branch limbs in 4 quadrants + striped hyphae + broad wart-block canopy (kind 2)
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int b = 0; b < dirs.length; b++) {
                int startY = trunkTop - 6 - (b % 2) * 2;
                int dx = dirs[b][0], dz = dirs[b][1];
                byte woodKind = dx != 0 ? (byte) 13 : (byte) 14;
                for (int s = 1; s <= 7; s++) {
                    int bx = cx + dx * s, bz = cz + dz * s, by = startY + (s / 2);
                    set(cells, w, d, h, bx, by, bz, woodKind);
                    if (s == 7 || s == 4) {
                        canopyBlob(cells, w, d, h, bx, by + 2, bz, s == 7 ? 5 : 4, (byte) 2, (byte) 7);
                    }
                }
            }
            canopyBlob(cells, w, d, h, cx, trunkTop + 3, cz, 7, (byte) 2, (byte) 7);
            return new Tree(w, d, h, cx, cz, cells);
        }

        private static void set(byte[] cells, int w, int d, int h, int x, int y, int z, byte kind) {
            if (x >= 0 && x < w && z >= 0 && z < d && y >= 0 && y < h) {
                cells[(z * w + x) * h + y] = kind;
            }
        }

        private static void canopyBlob(byte[] cells, int w, int d, int h, int ox, int oy, int oz, int rad, byte leaf, byte glass) {
            for (int y = oy - rad / 2; y <= oy + rad / 2; y++) {
                for (int z = oz - rad; z <= oz + rad; z++) {
                    for (int x = ox - rad; x <= ox + rad; x++) {
                        double dist = ((x - ox) * (x - ox) + (z - oz) * (z - oz)) / (double) (rad * rad)
                                + ((y - oy) * (y - oy)) / (double) Math.max(1, (rad / 2.0) * (rad / 2.0));
                        if (dist <= 1.0 && x >= 0 && x < w && z >= 0 && z < d && y >= 0 && y < h) {
                            byte cur = cells[(z * w + x) * h + y];
                            if (cur == 0) cells[(z * w + x) * h + y] = ((x + y + z) % 19 == 0) ? glass : leaf;
                        }
                    }
                }
            }
        }
    }

    private static final class Trees {
        static final Tree[] DATA = {Tree.loadOrGenerate(0), Tree.loadOrGenerate(1)};
    }

    static Tree tree(long hash) {
        return Trees.DATA[(int) Math.floorMod(hash, Trees.DATA.length)];
    }

    static int windingHeight() { return Ribbons.DATA.height; }
    static int cherryGridWidth() { return Cherry.DATA.width; }
    static int dunesGridWidth() { return Dunes.DATA.width; }
    static int rockVariantCount() { return RiverRocks.DATA.length; }
}
