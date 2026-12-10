package dev.greatsea.mixin;

import dev.greatsea.FarlandsBiomes;
import dev.greatsea.FarlandsWorld;
import dev.greatsea.GreatSea;
import dev.greatsea.MistBiomes;
import dev.greatsea.MistRegion;
import dev.greatsea.SeaBiomeContext;
import dev.greatsea.SeaTerrain;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceMixin {
    @Unique private volatile Map<ResourceKey<Biome>, Holder<Biome>> greatsea$oceanBiomes;
    @Unique private volatile boolean greatsea$lookedUp;

    @Inject(method = "createResolver", at = @At("RETURN"), cancellable = true)
    private void greatsea$wrapResolver(
            Climate.Sampler sampler, CallbackInfoReturnable<BiomeResolver> cir) {
        cir.setReturnValue(greatsea$wrap(cir.getReturnValue(), sampler));
    }

    @Inject(method = "createResolverForChunk", at = @At("RETURN"), cancellable = true)
    private void greatsea$wrapChunkResolver(
            Climate.Sampler sampler,
            int minQuartX,
            int minQuartY,
            int minQuartZ,
            int sizeQuartX,
            int sizeQuartY,
            int sizeQuartZ,
            CallbackInfoReturnable<BiomeResolver> cir) {
        cir.setReturnValue(greatsea$wrap(cir.getReturnValue(), sampler));
    }

    @Unique
    private BiomeResolver greatsea$wrap(BiomeResolver original, Climate.Sampler sampler) {
        if (!SeaBiomeContext.unstable(sampler)) return original;
        MultiNoiseBiomeSource self = (MultiNoiseBiomeSource) (Object) this;
        Long seedObj = SeaBiomeContext.seed(sampler);
        long seed = seedObj == null ? 0L : seedObj;
        return (x, y, z) -> {
            if (FarlandsBiomes.samplingNative() || SeaBiomeContext.samplingNative()) {
                return original.getNoiseBiome(x, y, z);
            }
            int bx = x * 4 + 2, bz = z * 4 + 2;
            if (FarlandsWorld.contains(bx, bz)) {
                var biome = FarlandsBiomes.get(self, seed, bx, bz, sampler);
                if (biome != null) return biome;
                Holder<Biome> base = original.getNoiseBiome(x, y, z);
                return MistRegion.contains(bx, bz) ? MistBiomes.map(self, seed, bx, bz, base) : base;
            }
            if (SeaTerrain.contains(GreatSea.CONFIG, bx, bz)) {
                if (!greatsea$lookedUp) {
                    var biomes = new HashMap<ResourceKey<Biome>, Holder<Biome>>();
                    self.possibleBiomes().forEach(b -> b.unwrapKey().ifPresent(k -> biomes.put(k, b)));
                    greatsea$oceanBiomes = Map.copyOf(biomes);
                    greatsea$lookedUp = true;
                }
                var key = SeaBiomeContext.biomeKey(GreatSea.CONFIG, seed, bx, bz, sampler);
                var biome = greatsea$oceanBiomes.get(key);
                if (biome != null) return biome;
            }
            Holder<Biome> base = original.getNoiseBiome(x, y, z);
            return MistRegion.contains(bx, bz) ? MistBiomes.map(self, seed, bx, bz, base) : base;
        };
    }
}
