package dev.greatsea;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** Native Nether climate above the void gap, and a saved custom biome beneath it. */
public final class UnderworldBiomeSource extends BiomeSource {
    public static final MapCodec<UnderworldBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BiomeSource.CODEC.fieldOf("nether").forGetter(source -> source.nether),
            Biome.CODEC.fieldOf("underworld").forGetter(source -> source.underworld)
    ).apply(instance, UnderworldBiomeSource::new));

    private final BiomeSource nether;
    private final Holder<Biome> underworld;

    public UnderworldBiomeSource(BiomeSource nether, Holder<Biome> underworld) {
        this.nether = nether;
        this.underworld = underworld;
    }

    public BiomeSource netherSource() {
        return nether;
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(nether.possibleBiomes().stream(), Stream.of(underworld));
    }

    @Override
    public BiomeResolver createResolver(Climate.Sampler sampler) {
        BiomeResolver netherResolver = nether.createResolver(sampler);
        return (x, y, z) -> y * 4 < UnstableNether.UNDERWORLD_TOP ? underworld : netherResolver.getNoiseBiome(x, y, z);
    }

    @Override
    public BiomeResolver createResolverForChunk(Climate.Sampler sampler, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        BiomeResolver netherResolver = nether.createResolverForChunk(sampler, minX, minY, minZ, maxX, maxY, maxZ);
        return (x, y, z) -> y * 4 < UnstableNether.UNDERWORLD_TOP ? underworld : netherResolver.getNoiseBiome(x, y, z);
    }
}
