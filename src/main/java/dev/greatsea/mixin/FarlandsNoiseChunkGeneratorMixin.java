package dev.greatsea.mixin;

import dev.greatsea.FarlandsGeneration;
import dev.greatsea.FarlandsWorld;
import dev.greatsea.SeedAccess;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class FarlandsNoiseChunkGeneratorMixin {
    private boolean unstableterrain$handles(ChunkAccess chunk) {
        return FarlandsWorld.supported((NoiseBasedChunkGenerator) (Object) this) && FarlandsGeneration.intersects(chunk);
    }

    @Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$generate(
            ChunkAccess chunk,
            Blender blender,
            RandomState noise,
            StructureManager structures,
            BiomeManager biomeManager,
            WorldGenRegion region,
            Set<Holder<Biome>> possibleBiomes,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (unstableterrain$handles(chunk) && FarlandsGeneration.fullyManaged(chunk)) {
            long seed = ((SeedAccess) (Object) noise).greatsea$seed();
            cir.setReturnValue(CompletableFuture.supplyAsync(
                    () -> FarlandsGeneration.fill(chunk, seed), Util.backgroundExecutor()));
        }
    }

    @Inject(method = "buildSurface", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$surface(
            ChunkAccess chunk,
            NoiseChunk noiseChunk,
            RandomState noise,
            BiomeManager biomeManager,
            Set<Holder<Biome>> possibleBiomes,
            MaterialRule materialRule,
            CallbackInfo ci) {
        if (!unstableterrain$handles(chunk)) return;
        if (FarlandsGeneration.fullyManaged(chunk)) ci.cancel();
        else FarlandsGeneration.fill(chunk, ((SeedAccess) (Object) noise).greatsea$seed());
    }

    @Inject(method = "buildSurface", at = @At("RETURN"))
    private void unstableterrain$edgeSurface(
            ChunkAccess chunk,
            NoiseChunk noiseChunk,
            RandomState noise,
            BiomeManager biomeManager,
            Set<Holder<Biome>> possibleBiomes,
            MaterialRule materialRule,
            CallbackInfo ci) {
        if (unstableterrain$handles(chunk) && !FarlandsGeneration.fullyManaged(chunk))
            FarlandsGeneration.fill(chunk, ((SeedAccess) (Object) noise).greatsea$seed());
    }

    @Inject(method = "generateCarvers", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$carve(
            ChunkAccess chunk,
            Blender blender,
            NoiseChunk noiseChunk,
            RandomState noise,
            BiomeManager biomeManager,
            WorldGenRegion region,
            MaterialRule materialRule,
            CallbackInfo ci) {
        if (unstableterrain$handles(chunk)) ci.cancel();
    }

    @Inject(method = "getBaseColumn", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$column(
            int x, int z, LevelHeightAccessor world, RandomState noise, CallbackInfoReturnable<NoiseColumn> cir) {
        if (!FarlandsWorld.supported((NoiseBasedChunkGenerator) (Object) this) || !FarlandsWorld.contains(x, z))
            return;
        long seed = ((SeedAccess) (Object) noise).greatsea$seed();
        BlockState[] states = new BlockState[world.getHeight()];
        for (int i = 0; i < states.length; i++)
            states[i] = FarlandsGeneration.state(seed, x, world.getMinY() + i, z);
        cir.setReturnValue(new NoiseColumn(world.getMinY(), states));
    }

    @Inject(method = "getBaseHeight", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$height(
            int x,
            int z,
            Heightmap.Types type,
            LevelHeightAccessor world,
            RandomState noise,
            CallbackInfoReturnable<Integer> cir) {
        if (!FarlandsWorld.supported((NoiseBasedChunkGenerator) (Object) this) || !FarlandsWorld.contains(x, z))
            return;
        long seed = ((SeedAccess) (Object) noise).greatsea$seed();
        int top = world.getMinY() - 1;
        for (int y = world.getMaxY(); y >= world.getMinY(); y--) {
            if (type.isOpaque().test(FarlandsGeneration.state(seed, x, y, z))) {
                top = y;
                break;
            }
        }
        cir.setReturnValue(top + 1);
    }
}
