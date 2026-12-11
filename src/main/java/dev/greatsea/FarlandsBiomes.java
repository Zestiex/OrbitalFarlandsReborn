package dev.greatsea;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;

public final class FarlandsBiomes {
    private static final Map<MultiNoiseBiomeSource, Map<ResourceKey<Biome>, Holder<Biome>>> LOOKUPS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile Map<ResourceKey<Biome>, Holder<Biome>> EXTRA_BIOMES = Map.of();

    public static void registerBiomes(Registry<Biome> registry) {
        var entries = new HashMap<ResourceKey<Biome>, Holder<Biome>>();
        for (var key : registry.registryKeySet()) {
            registry.get(key.identifier()).ifPresent(entry -> entries.put(key, entry));
        }
        EXTRA_BIOMES = Map.copyOf(entries);
        LOOKUPS.clear();
        CONTEXT.clear();
    }

    public static void clear() {
        CONTEXT.clear();
        LOOKUPS.clear();
        EXTRA_BIOMES = Map.of();
    }

    private static final List<ResourceKey<Biome>> CHUNKS = List.of(
            Biomes.PLAINS, Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.JUNGLE,
            Biomes.SNOWY_PLAINS, Biomes.SNOWY_TAIGA, Biomes.DARK_FOREST, Biomes.FLOWER_FOREST,
            Biomes.DESERT, Biomes.WINDSWEPT_HILLS, Biomes.BADLANDS, Biomes.MUSHROOM_FIELDS,
            Biomes.ICE_SPIKES, Biomes.CHERRY_GROVE, Biomes.SAVANNA, Biomes.OLD_GROWTH_SPRUCE_TAIGA);

    private record Context(MultiNoiseBiomeSource source, Climate.Sampler sampler) {}

    private static final Map<Long, Context> CONTEXT = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> NATIVE = ThreadLocal.withInitial(() -> false);

    public static boolean samplingNative() {
        return NATIVE.get();
    }

    private static ResourceKey<Biome> natural(long seed, int x, int z) {
        Context c = CONTEXT.get(seed);
        if (c != null) {
            NATIVE.set(true);
            try {
                return c.source.createResolver(c.sampler).getNoiseBiome(x >> 2, 20, z >> 2)
                        .unwrapKey().orElse(Biomes.PLAINS);
            } finally {
                NATIVE.remove();
            }
        }
        double climate = SeaTerrain.noise(seed + 859, x, z, 240);
        return climate < -.45 ? Biomes.SNOWY_TAIGA : climate < -.15 ? Biomes.TAIGA :
                climate < .15 ? Biomes.FOREST : climate < .45 ? Biomes.PLAINS : Biomes.DESERT;
    }

    /** Land climate sampled independently of the sea surrounding the physical Farlands. */
    static ResourceKey<Biome> floating(long seed, int x, int z) {
        var p = FarlandsWorld.project(x, z);
        int a = p.depth() - FarlandsTerrain.start(FarlandsTerrain.Stage.FLOATING);
        int b = p.tangent();
        Context c = CONTEXT.get(seed);
        if (c != null) {
            int climateX = a + (int) (SeaTerrain.hash(seed + 8581, 1, 0) & 65535) - 32768;
            int climateZ = b + (int) (SeaTerrain.hash(seed + 8582, 0, 1) & 65535) - 32768;
            NATIVE.set(true);
            try {
                var biome = c.source.createResolver(c.sampler).getNoiseBiome(climateX >> 2, 20, climateZ >> 2)
                        .unwrapKey().orElse(Biomes.PLAINS);
                String name = biome.identifier().getPath();
                if (!name.contains("ocean") && !name.contains("river") && !name.contains("beach")) return biome;
            } finally {
                NATIVE.remove();
            }
        }
        double heat = SeaTerrain.noise(seed + 8583, a, b, 620), wet = SeaTerrain.noise(seed + 8584, a, b, 510);
        if (heat < -.28) return wet > -.12 ? Biomes.SNOWY_TAIGA : Biomes.SNOWY_PLAINS;
        if (heat < -.05) return wet > .15 ? Biomes.TAIGA : wet > -.15 ? Biomes.BIRCH_FOREST : Biomes.WINDSWEPT_HILLS;
        if (heat < .22) return wet > .25 ? Biomes.FLOWER_FOREST : wet > .02 ? Biomes.FOREST : wet > -.23 ? Biomes.MEADOW : Biomes.PLAINS;
        return wet > .30 ? Biomes.JUNGLE : wet > -.10 ? Biomes.SAVANNA : Biomes.DESERT;
    }

    static int skin(long seed, int x, int z) {
        var biome = key(seed, x, z);
        if (biome.equals(Biomes.DESERT)) return 5;
        if (biome.equals(Biomes.BADLANDS) || biome.equals(Biomes.ERODED_BADLANDS)) return 37;
        if (biome.equals(Biomes.MUSHROOM_FIELDS)) return 39;
        if (biome.equals(Biomes.ICE_SPIKES) || biome.equals(Biomes.SNOWY_PLAINS) ||
                biome.equals(Biomes.SNOWY_TAIGA) || biome.equals(Biomes.SNOWY_SLOPES)) return 7;
        return 4;
    }

    private FarlandsBiomes() {}

    public static ResourceKey<Biome> key(long seed, int x, int z) {
        if (SpokelandsTerrain.contains(x, z)) return SpokelandsTerrain.biome(seed, x, z);
        var p = FarlandsWorld.project(x, z);
        return switch (FarlandsTerrain.stage(x, z)) {
            case GRAVEL, GRAVEL_AFTER_SPIKES, PLAINS, REPEATING, CORRUPTED, ORBITALS, PLAINS_HILLS -> Biomes.PLAINS;
            case SPIKES -> Biomes.SNOWY_SLOPES;
            case SPLIT -> FarlandsTerrain.bareSplit(x, z) ? Biomes.PLAINS :
                    Math.hypot(p.depth() - FarlandsTemple.center(), p.tangent()) < 640 ? Biomes.FOREST : natural(seed, x, z);
            case CHERRY -> Biomes.CHERRY_GROVE;
            case SAND_DUNES, SAND_FARLANDS -> Biomes.DESERT;
            case FLOATING -> floating(seed, x, z);
            case CHUNKS -> CHUNKS.get(FarlandsTerrain.chunkBiome(seed, x, z));
            case DECAY -> CHUNKS.get((int) (SeaTerrain.hash(seed + 860, Math.floorDiv(p.tangent(), 16), 0) & 7));
            case WATER -> Biomes.OCEAN;
            case SKYGRID -> Biomes.PLAINS;
        };
    }

    public static Holder<Biome> get(MultiNoiseBiomeSource source, long seed, int x, int z, Climate.Sampler sampler) {
        CONTEXT.putIfAbsent(seed, new Context(source, sampler));
        Map<ResourceKey<Biome>, Holder<Biome>> map = LOOKUPS.computeIfAbsent(source, s -> {
            var result = new HashMap<ResourceKey<Biome>, Holder<Biome>>();
            for (var biome : s.possibleBiomes()) biome.unwrapKey().ifPresent(k -> result.put(k, biome));
            return result;
        });
        var wanted = key(seed, x, z);
        var biome = map.get(wanted);
        return biome != null ? biome : EXTRA_BIOMES.get(wanted);
    }
}
