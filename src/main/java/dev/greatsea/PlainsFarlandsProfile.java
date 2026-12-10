package dev.greatsea;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/** Full-height Farlands Plains cross-section profile (procedural replacement when binary asset omitted). */
final class PlainsFarlandsProfile {
    static final int HEIGHT = 320;
    private static final int WIDTH;
    private static final float[] FIELD;

    private static final class Horizontal {
        long seed;
        double depth, tangent, value, lift, stretch, shear;
        boolean valid;
    }

    private static final ThreadLocal<Horizontal> HORIZONTAL = ThreadLocal.withInitial(Horizontal::new);

    static {
        InputStream stream = PlainsFarlandsProfile.class.getResourceAsStream("/assets/unstableterrain/farlands/plains-voxel-profile.bin.gz");
        if (stream != null) {
            try (var in = new DataInputStream(new GZIPInputStream(stream))) {
                if (in.readInt() != 0x50565831) throw new IOException("Invalid voxel plains profile");
                int w = in.readInt(), h = in.readInt();
                if (w < 1000 || w > 8192 || h != 320) throw new IOException("Invalid long plains dimensions");
                WIDTH = w;
                FIELD = new float[WIDTH * HEIGHT * 2];
                for (int i = 0; i < FIELD.length; i++) FIELD[i] = in.readFloat();
            } catch (IOException | NullPointerException e) {
                throw new ExceptionInInitializerError(e);
            }
        } else {
            WIDTH = 2048;
            FIELD = generateProceduralField(WIDTH, HEIGHT);
        }
    }

    /** Generates classic Farlands 2D cross-section galleries and soil-capped shelves. */
    private static float[] generateProceduralField(int width, int height) {
        float[] field = new float[width * height * 2];
        long salt = 0x504C41494E53464CL;
        for (int ix = 0; ix < width; ix++) {
            double gx = Math.cos(Math.PI * ix / (width - 1)) * 12.0;
            double gyBase = ix / 11.0;
            // Step from low-Y up through height-1
            double[] rawDens = new double[height];
            for (int iy = 0; iy < height; iy++) {
                int y = iy - 64;
                if (y <= -60) {
                    rawDens[iy] = 1.0;
                    continue;
                }
                double warp = 0.25 * SeaTerrain.noise(salt + 7, gyBase, y, 22);
                double n1 = FarlandsNatural.gradient2(salt + 11, gyBase * 1.15 + warp, y / 6.5);
                double n2 = 0.45 * FarlandsNatural.gradient2(salt + 19, gyBase * 2.3 + gx * 0.05, y / 3.2);
                double n3 = 0.16 * FarlandsNatural.gradient2(salt + 29, gyBase * 4.5, y / 1.8);
                double bias = y < 64 ? 0.18 : 0.08;
                rawDens[iy] = bias + n1 + n2 + n3;
            }
            for (int iy = 0; iy < height; iy++) {
                int idx = (iy * width + ix) * 2;
                float dens = (float) rawDens[iy];
                field[idx] = dens;
                // Channel 1 > 0.5 selects subsoil/dirt beneath exposed shelf roofs
                boolean exposedTop = dens > 0 && (iy + 1 < height && rawDens[iy + 1] <= 0 ||
                        (iy + 2 < height && rawDens[iy + 2] <= 0) ||
                        (iy + 3 < height && rawDens[iy + 3] <= 0));
                field[idx + 1] = exposedTop ? 1.0f : 0.0f;
            }
        }
        return field;
    }

    static int profileWidth() {
        return WIDTH;
    }

    private static double along(long seed, double depth, double tangent) {
        var cached = HORIZONTAL.get();
        if (cached.valid && cached.seed == seed && cached.depth == depth && cached.tangent == tangent) return cached.value;
        double x = tangent + (SeaTerrain.hash(seed, 915, 0) & 65535)
                + 7 * SeaTerrain.noise(seed + 9151, 1024, tangent, 1700)
                + 4 * SeaTerrain.noise(seed + 9152, 0, tangent, 650);
        x += .20 * SeaTerrain.noise(seed + 9161, 1024 * .005, tangent, 230)
                + .10 * SeaTerrain.noise(seed + 9162, 1024 * .004, tangent, 73);
        cached.lift = 0;
        cached.stretch = 0;
        cached.shear = 0;
        double period = 2 * (WIDTH - 1);
        x -= Math.floor(x / period) * period;
        cached.seed = seed;
        cached.depth = depth;
        cached.tangent = tangent;
        cached.value = x < WIDTH - 1 ? x : period - x;
        cached.valid = true;
        return cached.value;
    }

    static double density(long seed, double depth, double y, double tangent, double fallback) {
        return value(seed, depth, y, tangent, 0);
    }

    static int material(long seed, double depth, double y, double tangent) {
        return value(seed, depth, y, tangent, 0) > 0 ? (value(seed, depth, y, tangent, 1) > .5 ? 3 : 1) : 0;
    }

    static int orbitalMaterial(long seed, double depth, double y, double tangent) {
        return material(seed, depth, y, tangent);
    }

    private static double value(long seed, double depth, double y, double tangent, int channel) {
        if (y < -64 || y > 255) return channel == 0 ? -1 : 0;
        double x = along(seed, depth, tangent);
        var horizontal = HORIZONTAL.get();
        double fade = Math.max(0, Math.min(1, Math.min((y + 64) / 24.0, (255 - y) / 24.0)));
        double v = Math.max(0, Math.min(HEIGHT - 1, y + 64 + fade * (horizontal.lift + (y - 96) * horizontal.stretch)));
        x += horizontal.shear * Math.sin((y + 35) / 87.0);
        double period = 2 * (WIDTH - 1);
        x -= Math.floor(x / period) * period;
        x = x < WIDTH - 1 ? x : period - x;
        return sampled(x, v, channel);
    }

    private static double sampled(double x, double v, int channel) {
        int ix = (int) x, iy = (int) v;
        int x1 = Math.min(WIDTH - 1, ix + 1), y1 = Math.min(HEIGHT - 1, iy + 1);
        return SeaTerrain.lerp(
                SeaTerrain.lerp(FIELD[(iy * WIDTH + ix) * 2 + channel], FIELD[(iy * WIDTH + x1) * 2 + channel], x - ix),
                SeaTerrain.lerp(FIELD[(y1 * WIDTH + ix) * 2 + channel], FIELD[(y1 * WIDTH + x1) * 2 + channel], x - ix),
                v - iy);
    }
}
