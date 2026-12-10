package dev.greatsea;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;

/** Native Overworld climate selects the ordinary ocean family at the sea's raised water level. */
public final class SeaBiomeContext {
    private static final int COLD_SHORE_WIDTH = 32;

    public enum OceanClimate { FROZEN, COLD, TEMPERATE, LUKEWARM, WARM }

    private record Context(long seed, boolean unstable) {}

    private static final Map<Climate.Sampler, Context> CONTEXTS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Long, WeakReference<Climate.Sampler>> OCEAN_SAMPLERS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> NATIVE_BIOMES = ThreadLocal.withInitial(() -> false);
    private static final java.util.concurrent.atomic.AtomicLong BINDING_VERSION = new java.util.concurrent.atomic.AtomicLong();

    private static final class SamplerContext {
        Climate.Sampler sampler;
        long version = -1;
        Context context;
    }

    private static final ThreadLocal<SamplerContext> SAMPLER_CONTEXT = ThreadLocal.withInitial(SamplerContext::new);

    private static Context context(Climate.Sampler sampler) {
        var cached = SAMPLER_CONTEXT.get();
        long version = BINDING_VERSION.get();
        if (cached.sampler == sampler && cached.version == version) return cached.context;
        cached.sampler = sampler;
        cached.context = CONTEXTS.get(sampler);
        cached.version = version;
        return cached.context;
    }

    private SeaBiomeContext() {}

    public static void register(Climate.Sampler sampler, long seed) {
        register(sampler, seed, false);
    }

    public static void register(Climate.Sampler sampler, long seed, boolean unstable) {
        CONTEXTS.put(sampler, new Context(seed, unstable));
        BINDING_VERSION.incrementAndGet();
        if (unstable) registerOcean(sampler, seed);
    }

    /** Called only for a verified Overworld density field; Nether/End cannot overwrite it. */
    public static void registerOcean(Climate.Sampler sampler, long seed) {
        OCEAN_SAMPLERS.putIfAbsent(seed, new WeakReference<>(sampler));
        WeakReference<Climate.Sampler> previous = OCEAN_SAMPLERS.get(seed);
        if (previous.get() == null) OCEAN_SAMPLERS.put(seed, new WeakReference<>(sampler));
    }

    public static Long seed(Climate.Sampler sampler) {
        Context context = context(sampler);
        return context == null ? null : context.seed();
    }

    public static boolean unstable(Climate.Sampler sampler) {
        Context context = context(sampler);
        return context != null && context.unstable();
    }

    public static boolean samplingNative() {
        return NATIVE_BIOMES.get();
    }

    /** Preserve native mainland surface rules while the stored dry shore remains a beach biome. */
    public static <T> T nativeBiomeQuery(java.util.function.Supplier<T> query) {
        boolean previous = NATIVE_BIOMES.get();
        NATIVE_BIOMES.set(true);
        try {
            return query.get();
        } finally {
            NATIVE_BIOMES.set(previous);
        }
    }

    private static Climate.Sampler sampler(long seed) {
        var reference = OCEAN_SAMPLERS.get(seed);
        return reference == null ? null : reference.get();
    }

    private static int quartCenter(int value) {
        return Math.floorDiv(value, 4) * 4 + 2;
    }

    private static double temperature(SeaConfig config, long seed, int x, int z, Climate.Sampler sampler) {
        x = quartCenter(x);
        z = quartCenter(z);
        double inland = SeaTerrain.shoreDistance(config, x, z) - config.coldOceanInset;
        if (inland <= 0) return 1;
        double nativeTemperature = sampler == null ? Math.max(-1, Math.min(1,
                2.35 * (.82 * SeaTerrain.noise(seed + 603, x, z, 8192) + .18 * SeaTerrain.noise(seed + 604, x, z, 2048)))) :
                Climate.unquantizeCoord(sampler.sample(x >> 2, 0, z >> 2).temperature());
        return SeaTerrain.lerp(1, nativeTemperature, SeaTerrain.smooth(inland / 2048));
    }

    public static OceanClimate climate(SeaConfig config, long seed, int x, int z) {
        return climate(config, seed, x, z, sampler(seed));
    }

    public static OceanClimate climate(SeaConfig config, long seed, int x, int z, Climate.Sampler sampler) {
        double temperature = temperature(config, seed, x, z, sampler);
        if (temperature < -.45) return OceanClimate.FROZEN;
        if (temperature < -.15) return OceanClimate.COLD;
        if (temperature < .2) return OceanClimate.TEMPERATE;
        if (temperature < .55) return OceanClimate.LUKEWARM;
        return OceanClimate.WARM;
    }

    public static boolean deep(long seed, int x, int z, Climate.Sampler sampler) {
        x = quartCenter(x);
        z = quartCenter(z);
        double continents = sampler == null ? SeaTerrain.noise(seed + 607, x, z, 6144) :
                Climate.unquantizeCoord(sampler.sample(x >> 2, 0, z >> 2).continentalness());
        return sampler == null ? continents < 0 : continents < -.455;
    }

    /** All sandy dry shores use beach, including the inland rise and its narrow upper cap. */
    public static boolean beach(SeaConfig config, long seed, int x, int z) {
        double raw = SeaTerrain.shoreDistance(config, x, z);
        if (!config.enabled || raw < 0) return false;
        if (raw >= config.beachWidth + config.underwaterSlopeWidth + config.coastWaviness + SeaTerrain.FLOOR_TRANSITION_WIDTH) return false;
        double distance = SeaTerrain.shoreDistance(config, seed, x, z);
        return distance < config.beachWidth || Math.round(SeaTerrain.height(config, seed, x, z, 64)) >= config.seaLevel - 1;
    }

    public static ResourceKey<Biome> biomeKey(SeaConfig config, long seed, int x, int z) {
        return biomeKey(config, seed, x, z, sampler(seed));
    }

    private static final class BiomeColumns {
        SeaConfig config;
        long seed, settings;
        Climate.Sampler sampler;
        final long[] positions = new long[4096];
        @SuppressWarnings("unchecked")
        final ResourceKey<Biome>[] keys = (ResourceKey<Biome>[]) new ResourceKey<?>[4096];
    }

    private static final ThreadLocal<BiomeColumns> BIOME_COLUMNS = ThreadLocal.withInitial(BiomeColumns::new);

    private static long settings(SeaConfig c) {
        long h = c.enabled ? 1 : 0;
        h = h * 31 + c.innerBoundary;
        h = h * 31 + c.outerBoundary;
        h = h * 31 + c.beachWidth;
        h = h * 31 + c.coastWaviness;
        h = h * 31 + c.underwaterSlopeWidth;
        h = h * 31 + c.seaLevel;
        h = h * 31 + c.beachPeakY;
        h = h * 31 + c.mainlandJoinY;
        h = h * 31 + c.mainlandPreserveTopY;
        h = h * 31 + c.minFloorY;
        h = h * 31 + c.maxFloorY;
        h = h * 31 + c.coldOceanInset;
        return h;
    }

    public static ResourceKey<Biome> biomeKey(SeaConfig config, long seed, int x, int z, Climate.Sampler sampler) {
        x = quartCenter(x);
        z = quartCenter(z);
        var cache = BIOME_COLUMNS.get();
        long stamp = settings(config);
        if (cache.config != config || cache.seed != seed || cache.settings != stamp || cache.sampler != sampler) {
            java.util.Arrays.fill(cache.keys, null);
            cache.config = config;
            cache.seed = seed;
            cache.settings = stamp;
            cache.sampler = sampler;
        }
        long position = ((long) x << 32) ^ (z & 0xffffffffL);
        long mixed = position ^ (position >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        int slot = (int) mixed & 4095;
        if (cache.keys[slot] != null && cache.positions[slot] == position) return cache.keys[slot];
        var key = uncachedBiomeKey(config, seed, x, z, sampler);
        cache.positions[slot] = position;
        cache.keys[slot] = key;
        return key;
    }

    static ResourceKey<Biome> uncachedBiomeKey(SeaConfig config, long seed, int x, int z, Climate.Sampler sampler) {
        if (beach(config, seed, x, z)) return Biomes.BEACH;
        if (coldShore(config, seed, x, z)) return Biomes.COLD_OCEAN;
        var climate = climate(config, seed, x, z, sampler);
        if (climate == OceanClimate.WARM) return Biomes.WARM_OCEAN;
        boolean deep = deep(seed, x, z, sampler);
        return switch (climate) {
            case FROZEN -> deep ? Biomes.DEEP_FROZEN_OCEAN : Biomes.FROZEN_OCEAN;
            case COLD -> deep ? Biomes.DEEP_COLD_OCEAN : Biomes.COLD_OCEAN;
            case TEMPERATE -> deep ? Biomes.DEEP_OCEAN : Biomes.OCEAN;
            case LUKEWARM -> deep ? Biomes.DEEP_LUKEWARM_OCEAN : Biomes.LUKEWARM_OCEAN;
            case WARM -> Biomes.WARM_OCEAN;
        };
    }

    /** Thirteen horizontal blocks of water next to the actual dry sand, following its curves. */
    public static boolean coldShore(SeaConfig config, long seed, int x, int z) {
        if (!config.enabled || !SeaTerrain.contains(config, x, z) || beach(config, seed, x, z)) return false;
        double raw = SeaTerrain.shoreDistance(config, x, z);
        if (raw > config.beachWidth + config.coastWaviness + config.underwaterSlopeWidth) return false;
        double distance = SeaTerrain.wetShoreOffset(config, seed, x, z);
        if (distance < 0 || distance > 2 * COLD_SHORE_WIDTH) return false;
        double dx = SeaTerrain.wetShoreOffset(config, seed, x + 1, z) - distance;
        double dz = SeaTerrain.wetShoreOffset(config, seed, x, z + 1) - distance;
        return distance < COLD_SHORE_WIDTH * Math.max(.1, Math.hypot(dx, dz));
    }

    public static boolean isOcean(ResourceKey<Biome> key) {
        return key.equals(Biomes.WARM_OCEAN) || key.equals(Biomes.LUKEWARM_OCEAN) ||
                key.equals(Biomes.DEEP_LUKEWARM_OCEAN) || key.equals(Biomes.OCEAN) ||
                key.equals(Biomes.DEEP_OCEAN) || key.equals(Biomes.COLD_OCEAN) ||
                key.equals(Biomes.DEEP_COLD_OCEAN) || key.equals(Biomes.FROZEN_OCEAN) ||
                key.equals(Biomes.DEEP_FROZEN_OCEAN);
    }

    public static boolean cold(SeaConfig config, long seed, int x, int z) {
        var climate = climate(config, seed, x, z);
        return climate == OceanClimate.COLD || climate == OceanClimate.FROZEN;
    }

    /** A continuous transition lets coherent sand/gravel patches overlap climate boundaries. */
    public static double coldBlend(SeaConfig config, long seed, int x, int z) {
        return SeaTerrain.smooth((-.11 - temperature(config, seed, x, z, sampler(seed))) / .08);
    }
}
