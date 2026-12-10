package dev.greatsea;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/** The saved Nether settings key opts in independently of the Great Sea settings. */
public final class UnstableNether {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("greatsea", "unstable_nether");
    public static final ResourceKey<NoiseGeneratorSettings> SETTINGS = ResourceKey.create(Registries.NOISE_SETTINGS, ID);
    public static final int MIN_Y = -320, HEIGHT = 576, UNDERWORLD_TOP = -128;

    private UnstableNether() {}

    public static void initialize() {
        Registry.register(BuiltInRegistries.BIOME_SOURCE, ID, UnderworldBiomeSource.CODEC);
    }

    public static boolean supported(ChunkGenerator generator) {
        return generator instanceof NoiseBasedChunkGenerator noise && noise.stable(SETTINGS);
    }

    public static boolean supported(ServerLevel world) {
        return world.dimension().equals(Level.NETHER) && supported(world.getChunkSource().getGenerator());
    }
}
