package dev.greatsea;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/** 1,024 complete 16x16 terrain chunk height profiles. */
final class RandomChunkReference {
    private static final short[] HEIGHTS = load();

    private static short[] load() {
        InputStream stream = RandomChunkReference.class.getResourceAsStream("/assets/greatsea/random-chunk-heights.bin.gz");
        if (stream != null) {
            try (var in = new DataInputStream(new GZIPInputStream(stream))) {
                if (in.readInt() != 0x55524331 || in.readInt() != 1024) {
                    throw new IllegalStateException("Invalid random chunk heights");
                }
                short[] h = new short[1024 * 256];
                for (int i = 0; i < h.length; i++) h[i] = in.readShort();
                return h;
            } catch (IOException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        // Original procedural generator for 1,024 distinct 16x16 chunk height profiles
        short[] h = new short[1024 * 256];
        for (int profile = 0; profile < 1024; profile++) {
            long pSeed = SeaTerrain.hash(9101L, profile, 31L);
            double base = 52.0 + 82.0 * SeaTerrain.unit(SeaTerrain.hash(pSeed, 1, 2));
            double tiltX = (SeaTerrain.unit(SeaTerrain.hash(pSeed, 3, 4)) - 0.5) * 2.2;
            double tiltZ = (SeaTerrain.unit(SeaTerrain.hash(pSeed, 5, 6)) - 0.5) * 2.2;
            double amp = 4.0 + 18.0 * SeaTerrain.unit(SeaTerrain.hash(pSeed, 7, 8));
            boolean terraced = (profile & 7) == 5;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    double n = SeaTerrain.noise(pSeed, lx, lz, 9.5);
                    double raw = base + tiltX * (lx - 7.5) + tiltZ * (lz - 7.5) + amp * n;
                    if (terraced) raw = Math.round(raw / 4.0) * 4.0;
                    int y = Math.max(44, Math.min(220, (int) Math.round(raw)));
                    h[profile * 256 + lz * 16 + lx] = (short) y;
                }
            }
        }
        return h;
    }

    static int height(long seed, int x, int z) {
        long h = SeaTerrain.hash(seed + 856, Math.floorDiv(x, 16), Math.floorDiv(z, 16));
        int profile = (int) (h & 1023), lx = Math.floorMod(x, 16), lz = Math.floorMod(z, 16);
        if ((h & 1024) != 0) lx = 15 - lx;
        if ((h & 2048) != 0) {
            int swap = lx;
            lx = lz;
            lz = swap;
        }
        return HEIGHTS[profile * 256 + lz * 16 + lx];
    }
}
