package dev.greatsea;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/** Smooth coastal rise field; supports optional asset override or procedural generation. */
final class BeachReference {
    private static final int WIDTH = 101, DEPTH = 256;
    private static final float[] HEIGHTS = load();

    private static float[] load() {
        InputStream stream = BeachReference.class.getResourceAsStream("/assets/greatsea/beach-reference-height.bin.gz");
        if (stream != null) {
            try (var in = new DataInputStream(new GZIPInputStream(stream))) {
                if (in.readInt() != 0x55424832 || in.readInt() != WIDTH || in.readInt() != DEPTH || in.readInt() != 4) {
                    throw new IllegalStateException("Invalid beach height field");
                }
                float[] h = new float[WIDTH * DEPTH];
                for (int i = 0; i < h.length; i++) h[i] = in.readShort() / 100f;
                return h;
            } catch (IOException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        // Original procedural monotonic coastal rise field: x=0 near 130, x=100 near 219
        float[] h = new float[WIDTH * DEPTH];
        for (int z = 0; z < DEPTH; z++) {
            double phi = Math.PI * z / (DEPTH - 1);
            double alongUndulation = 3.2 * Math.cos(phi * 2.0) + 1.4 * Math.cos(phi * 5.0);
            for (int x = 0; x < WIDTH; x++) {
                double t = x / (double) (WIDTH - 1);
                double s = SeaTerrain.ramp(t);
                double duneMod = 1.8 * Math.sin(t * Math.PI) * Math.cos(phi * 3.0);
                h[z * WIDTH + x] = (float) (130.0 + (89.0 + alongUndulation) * s + duneMod);
            }
        }
        return h;
    }

    private static int reflected(int i, int size) {
        int p = Math.floorMod(i, 2 * (size - 1));
        return p < size ? p : 2 * (size - 1) - p;
    }

    private static double sample(int x, int z) {
        return HEIGHTS[reflected(z, DEPTH) * WIDTH + Math.max(0, Math.min(WIDTH - 1, x))];
    }

    private static double cubic(double a, double b, double c, double d, double t) {
        return b + .5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
    }

    private static double row(int x, int z, double t) {
        return cubic(sample(x - 1, z), sample(x, z), sample(x + 1, z), sample(x + 2, z), t);
    }

    static double measured(double t, double along) {
        double x = Math.max(0, Math.min(1, t)) * 100, z = along / 4;
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        return cubic(row(ix, iz - 1, x - ix), row(ix, iz, x - ix), row(ix, iz + 1, x - ix), row(ix, iz + 2, x - ix), z - iz);
    }

    static double rise(double t, double along) {
        double start = measured(0, along), end = measured(1, along);
        double shape = Math.max(0, Math.min(1, (measured(t, along) - start) / Math.max(1e-6, end - start)));
        double fade = SeaTerrain.smooth(t / .10) * SeaTerrain.smooth((1 - t) / .10);
        return SeaTerrain.lerp(SeaTerrain.ramp(t), shape, fade);
    }
}
