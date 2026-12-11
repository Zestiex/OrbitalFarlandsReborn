package dev.greatsea;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;

public final class MistBiomes {
    private MistBiomes() {}

    public static final ResourceKey<Biome> OCEAN = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("greatsea", "mist_frozen_ocean"));
    public static final ResourceKey<Biome> DEEP_OCEAN = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("greatsea", "mist_deep_frozen_ocean"));
    private static volatile Map<ResourceKey<Biome>, Holder<Biome>> EXTRA = Map.of();

    public static void registerBiomes(Registry<Biome> registry) {
        var map = new HashMap<ResourceKey<Biome>, Holder<Biome>>();
        for (var key : List.of(OCEAN, DEEP_OCEAN)) {
            registry.get(key).ifPresent(holder -> map.put(key, holder));
        }
        EXTRA = Map.copyOf(map);
        LOOKUPS.clear();
    }

    public static void clear() {
        LOOKUPS.clear();
        EXTRA = Map.of();
    }

    private static final Set<ResourceKey<Biome>> COLD = Set.of(
            Biomes.SNOWY_PLAINS, Biomes.SNOWY_TAIGA, Biomes.SNOWY_SLOPES, Biomes.GROVE,
            Biomes.FROZEN_PEAKS, Biomes.JAGGED_PEAKS, Biomes.ICE_SPIKES, Biomes.FROZEN_RIVER,
            Biomes.FROZEN_OCEAN, Biomes.DEEP_FROZEN_OCEAN, Biomes.SNOWY_BEACH);
    private static final Map<MultiNoiseBiomeSource, Map<ResourceKey<Biome>, Holder<Biome>>> LOOKUPS =
            Collections.synchronizedMap(new WeakHashMap<>());

    public static boolean cold(ResourceKey<Biome> key) {
        return COLD.contains(key) || key.equals(OCEAN) || key.equals(DEEP_OCEAN);
    }

    public static ResourceKey<Biome> key(long seed, int x, int z, ResourceKey<Biome> original) {
        if (!MistRegion.frost(seed, x, z)) return original;
        if (original.equals(Biomes.FROZEN_OCEAN)) return OCEAN;
        if (original.equals(Biomes.DEEP_FROZEN_OCEAN)) return DEEP_OCEAN;
        if (cold(original)) return original;
        String id = original.identifier().getPath();
        if (id.contains("ocean")) return id.contains("deep") ? DEEP_OCEAN : OCEAN;
        if (id.contains("river")) return Biomes.FROZEN_RIVER;
        if (id.contains("beach") || id.equals("stony_shore")) return Biomes.SNOWY_BEACH;
        if (id.contains("peaks")) return Biomes.FROZEN_PEAKS;
        if (id.contains("windswept") || id.contains("slopes")) return Biomes.SNOWY_SLOPES;
        double n = SeaTerrain.noise(seed + 14702, x, z, 900);
        return n > .36 ? Biomes.GROVE : n > -.18 ? Biomes.SNOWY_TAIGA : Biomes.SNOWY_PLAINS;
    }

    public static Holder<Biome> map(MultiNoiseBiomeSource source, long seed, int x, int z, Holder<Biome> original) {
        var key = key(seed, x, z, original.unwrapKey().orElse(Biomes.PLAINS));
        if (original.is(key)) return original;
        var lookup = LOOKUPS.computeIfAbsent(source, s -> {
            var m = new HashMap<ResourceKey<Biome>, Holder<Biome>>();
            s.possibleBiomes().forEach(b -> b.unwrapKey().ifPresent(k -> m.put(k, b)));
            return Map.copyOf(m);
        });
        var result = EXTRA.getOrDefault(key, lookup.get(key));
        if (result == null) throw new IllegalStateException("Missing cold biome " + key);
        return result;
    }
}
