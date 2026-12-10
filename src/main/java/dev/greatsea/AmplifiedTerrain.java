package dev.greatsea;

import com.mojang.serialization.MapCodec;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Interval;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** The vanilla Amplified preset in a bounded square ring inside the Great Sea. */
public final class AmplifiedTerrain {
    public static final int START = 128_000, END = 240_000;
    public static final int TRANSITION = 1536;

    /** Smooth at both ends, with zero slope at the untouched native terrain. */
    public static double weight(int x, int z) {
        long radius = Math.max(Math.abs((long) x), Math.abs((long) z));
        double t = Math.max(0, Math.min(1, Math.min((radius - START) / (double) TRANSITION, (END - radius) / (double) TRANSITION)));
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private record Blend(DensityFunction normal, DensityFunction amplified) implements DensityFunction {
        @Override
        public DensitySampler compileSampler(CompileContext context) {
            DensitySampler normalSampler = normal.compileSampler(context);
            DensitySampler amplifiedSampler = amplified.compileSampler(context);
            return new DensitySampler() {
                @Override
                public void sampleVolume(SamplerContext ctx, DensityBuffer buffer, DensityVolume volume) {
                    int minX = volume.minBlockX(), maxX = volume.maxBlockX();
                    int minZ = volume.minBlockZ(), maxZ = volume.maxBlockZ();
                    long minCornerRadius = Math.min(
                            Math.max(minX <= 0 && maxX >= 0 ? 0 : Math.min(Math.abs((long) minX), Math.abs((long) maxX)),
                                     minZ <= 0 && maxZ >= 0 ? 0 : Math.min(Math.abs((long) minZ), Math.abs((long) maxZ))),
                            Long.MAX_VALUE);
                    long maxCornerRadius = Math.max(
                            Math.max(Math.abs((long) minX), Math.abs((long) maxX)),
                            Math.max(Math.abs((long) minZ), Math.abs((long) maxZ)));
                    if (maxCornerRadius <= START || minCornerRadius >= END) {
                        normalSampler.sampleVolume(ctx, buffer, volume);
                        return;
                    }
                    if (minCornerRadius >= START + TRANSITION && maxCornerRadius <= END - TRANSITION) {
                        amplifiedSampler.sampleVolume(ctx, buffer, volume);
                        return;
                    }
                    DensitySampler.sampleVolumeNaive(ctx, buffer, volume, this);
                }

                @Override
                public float sampleValue(SamplerContext ctx, int x, int y, int z) {
                    double w = weight(x, z);
                    if (w <= 0) return normalSampler.sampleValue(ctx, x, y, z);
                    if (w >= 1) return amplifiedSampler.sampleValue(ctx, x, y, z);
                    float a = normalSampler.sampleValue(ctx, x, y, z);
                    return (float) (a + (amplifiedSampler.sampleValue(ctx, x, y, z) - a) * w);
                }
            };
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            DensityFunction nextNormal = rule.rewrite(normal);
            DensityFunction nextAmplified = rule.rewrite(amplified);
            if (nextNormal == normal && nextAmplified == amplified) return this;
            return new Blend(nextNormal, nextAmplified);
        }

        @Override
        public Interval range() {
            return Interval.encapsulating(normal.range(), amplified.range());
        }

        @Override
        public int domainAxes() {
            return normal.domainAxes() | amplified.domainAxes() | AXIS_X | AXIS_Z;
        }

        @Override
        public MapCodec<? extends DensityFunction> codec() {
            return normal.codec();
        }
    }

    public static RandomState blendNoise(RandomState original, NoiseGeneratorSettings amplifiedSettings, long seed) {
        var a = ((RandomStateAccess) (Object) original).greatsea$router();
        var b = amplifiedSettings.noiseRouter();
        var router = new NoiseRouter(
                b.temperature(),
                b.vegetation(),
                b.continents(),
                b.erosion(),
                b.depth(),
                b.ridges(),
                new Blend(a.chunkSurfaceLevel(), b.chunkSurfaceLevel()),
                new Blend(a.finalDensity(), b.finalDensity()));
        return RandomState.create(
                ((RandomStateAccess) (Object) original).greatsea$noises(),
                seed,
                amplifiedSettings.useLegacyRandomSource(),
                amplifiedSettings.defaultBlock(),
                amplifiedSettings.seaLevel(),
                router);
    }

    public record Delegate(NoiseBasedChunkGenerator generator, RandomState noise) {}

    private record Context(Holder<NoiseGeneratorSettings> settings, RandomState noise,
                           Map<NoiseBasedChunkGenerator, Delegate> generators) {}

    private static final Map<RandomState, Context> CONTEXTS = Collections.synchronizedMap(new WeakHashMap<>());

    private AmplifiedTerrain() {}

    public static boolean contains(int x, int z) {
        long radius = Math.max(Math.abs((long) x), Math.abs((long) z));
        return radius >= START && radius < Math.min(END, GreatSea.CONFIG.innerBoundary - 16L)
                && !SeaTerrain.intersects(GreatSea.CONFIG, x & ~15, z & ~15);
    }

    public static boolean contains(ChunkAccess chunk) {
        return contains(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ());
    }

    public static void register(RandomState original, RegistryAccess registries, long seed) {
        var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.AMPLIFIED);
        RandomState noise = blendNoise(original, settings.value(), seed);
        CONTEXTS.put(original, new Context(settings, noise, new WeakHashMap<>()));
    }

    public static Delegate delegate(NoiseBasedChunkGenerator original, RandomState noise) {
        if (!UnstableWorldGen.isUnstable(original)) return null;
        var context = CONTEXTS.get(noise);
        if (context == null) return null;
        synchronized (context.generators()) {
            return context.generators().computeIfAbsent(original,
                    g -> new Delegate(new NoiseBasedChunkGenerator(g.getBiomeSource(), context.settings()), context.noise()));
        }
    }
}
