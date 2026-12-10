package dev.greatsea;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/** Coastal height profile across beach and shelf; procedurally synthesized when no sample asset is present. */
final class BeachSample {
    static final int WIDTH = 294, LENGTH = 1025, WATER = 139;
    private static final short[] HEIGHTS = load();

    private static short[] load() {
        InputStream stream = BeachSample.class.getResourceAsStream("/assets/greatsea/beach-sample.bin.gz");
        if (stream != null) {
            try (var in = new DataInputStream(new GZIPInputStream(stream))) {
                if (in.readInt() != 0x55424831 || in.readInt() != WIDTH || in.readInt() != LENGTH) {
                    throw new IOException("Invalid beach sample");
                }
                short[] h = new short[WIDTH * LENGTH];
                for (int i = 0; i < h.length; i++) h[i] = in.readShort();
                return h;
            } catch (IOException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        short[] h = new short[WIDTH * LENGTH];
        for (int b = 0; b < LENGTH; b++) {
            double alongNoise = 2.4 * SeaTerrain.noise(401L, b, 0, 96) + 0.9 * SeaTerrain.noise(402L, 0, b, 28);
            for (int a = 0; a < WIDTH; a++) {
                double t = a / (double) (WIDTH - 1);
                double elevation = SeaTerrain.lerp(WATER - 14.0, WATER + 10.0, SeaTerrain.smooth(t));
                double ripple = 1.2 * SeaTerrain.noise(403L, a, b, 42);
                h[b * WIDTH + a] = (short) Math.round(elevation + alongNoise * t + ripple);
            }
        }
        return h;
    }

    private static int acrossIndex(int x) {
        int p = Math.floorMod(x, 2 * WIDTH);
        return p < WIDTH ? p : 2 * WIDTH - 1 - p;
    }

    static int measured(int across, int along) {
        return HEIGHTS[Math.max(0, Math.min(LENGTH - 1, along)) * WIDTH + acrossIndex(across)];
    }

    static double height(double across, double along, int seaLevel) {
        int a = (int) Math.floor(across), b = (int) Math.floor(along);
        double u = across - a, v = along - b;
        double h = SeaTerrain.lerp(
                SeaTerrain.lerp(measured(a, b), measured(a + 1, b), u),
                SeaTerrain.lerp(measured(a, b + 1), measured(a + 1, b + 1), u),
                v);
        return h + seaLevel - WATER;
    }
}
