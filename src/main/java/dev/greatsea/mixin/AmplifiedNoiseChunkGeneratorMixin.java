package dev.greatsea.mixin;

import dev.greatsea.AmplifiedTerrain;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class AmplifiedNoiseChunkGeneratorMixin {
    private AmplifiedTerrain.Delegate unstableterrain$delegate(RandomState noise, ChunkAccess chunk) {
        return AmplifiedTerrain.contains(chunk)
                ? AmplifiedTerrain.delegate((NoiseBasedChunkGenerator) (Object) this, noise)
                : null;
    }

    @Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$terrain(
            ChunkAccess chunk,
            Blender blender,
            RandomState noise,
            StructureManager structures,
            BiomeManager biomeManager,
            WorldGenRegion region,
            Set<Holder<Biome>> possibleBiomes,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        var d = unstableterrain$delegate(noise, chunk);
        if (d != null)
            cir.setReturnValue(d.generator().buildTerrain(
                    chunk, blender, d.noise(), structures, biomeManager, region, possibleBiomes));
    }

    @Inject(method = "getBaseHeight", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$height(
            int x,
            int z,
            Heightmap.Types type,
            LevelHeightAccessor world,
            RandomState noise,
            CallbackInfoReturnable<Integer> cir) {
        if (!AmplifiedTerrain.contains(x, z)) return;
        var d = AmplifiedTerrain.delegate((NoiseBasedChunkGenerator) (Object) this, noise);
        if (d != null) cir.setReturnValue(d.generator().getBaseHeight(x, z, type, world, d.noise()));
    }

    @Inject(method = "getBaseColumn", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$column(
            int x,
            int z,
            LevelHeightAccessor world,
            RandomState noise,
            CallbackInfoReturnable<NoiseColumn> cir) {
        if (!AmplifiedTerrain.contains(x, z)) return;
        var d = AmplifiedTerrain.delegate((NoiseBasedChunkGenerator) (Object) this, noise);
        if (d != null) cir.setReturnValue(d.generator().getBaseColumn(x, z, world, d.noise()));
    }
}
