package dev.greatsea.mixin;

import dev.greatsea.GreatSea;
import dev.greatsea.MainlandJoin;
import dev.greatsea.OceanFloorMaterials;
import dev.greatsea.SeaConfig;
import dev.greatsea.SeaGeneration;
import dev.greatsea.SeaTerrain;
import dev.greatsea.SeedAccess;
import dev.greatsea.VanillaOceanTerrain;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseChunkGeneratorMixin {
    private boolean greatsea$handles(ChunkAccess chunk) {
        return SeaGeneration.supported((NoiseBasedChunkGenerator) (Object) this) && SeaGeneration.intersects(chunk);
    }

    @Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
    private void greatsea$generate(
            ChunkAccess chunk,
            Blender blender,
            RandomState noise,
            StructureManager structures,
            BiomeManager biomeManager,
            WorldGenRegion region,
            Set<Holder<Biome>> possibleBiomes,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (greatsea$handles(chunk) && !SeaGeneration.needsVanilla(chunk, ((SeedAccess) (Object) noise).greatsea$seed())) {
            long seed = ((SeedAccess) (Object) noise).greatsea$seed();
            cir.setReturnValue(CompletableFuture.supplyAsync(
                    () -> SeaGeneration.fill(chunk, seed, false), Util.backgroundExecutor()));
        }
    }

    @Inject(method = "buildSurface", at = @At("HEAD"), cancellable = true)
    private void greatsea$surface(
            ChunkAccess chunk,
            NoiseChunk noiseChunk,
            RandomState noise,
            BiomeManager biomeManager,
            Set<Holder<Biome>> possibleBiomes,
            MaterialRule materialRule,
            CallbackInfo ci) {
        if (!greatsea$handles(chunk)) return;
        long seed = ((SeedAccess) (Object) noise).greatsea$seed();
        if (!SeaGeneration.needsVanilla(chunk, seed)) ci.cancel();
        else SeaGeneration.fill(chunk, seed, true);
    }

    @Inject(method = "buildSurface", at = @At("RETURN"))
    private void greatsea$edgeSurface(
            ChunkAccess chunk,
            NoiseChunk noiseChunk,
            RandomState noise,
            BiomeManager biomeManager,
            Set<Holder<Biome>> possibleBiomes,
            MaterialRule materialRule,
            CallbackInfo ci) {
        if (greatsea$handles(chunk) && SeaGeneration.needsVanilla(chunk, ((SeedAccess) (Object) noise).greatsea$seed()))
            SeaGeneration.finishShoreSurface(chunk);
    }

    @Redirect(
            method = "buildSurface",
            at = @At(
                    value = "INVOKE",
                    target =
                            "Lnet/minecraft/world/level/levelgen/material/MaterialSystem;buildSurface(Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/biome/BiomeManager;Lnet/minecraft/world/level/levelgen/WorldGenerationContext;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/NoiseChunk;Lnet/minecraft/world/level/levelgen/material/rule/MaterialRule;Ljava/util/Set;)V"))
    private void greatsea$nativeMainlandSkin(
            MaterialSystem system,
            RandomState noise,
            BiomeManager access,
            WorldGenerationContext context,
            ChunkAccess chunk,
            NoiseChunk noiseChunk,
            MaterialRule rule,
            Set<Holder<Biome>> biomes) {
        if (greatsea$handles(chunk) && SeaGeneration.needsVanilla(chunk, ((SeedAccess) (Object) noise).greatsea$seed())) {
            access = SeaGeneration.nativeSurfaceBiomes(
                    access,
                    ((NoiseBasedChunkGenerator) (Object) this).getBiomeSource(),
                    noise.createClimateSampler(SamplerContext.EMPTY_UNCACHED));
        }
        system.buildSurface(noise, access, context, chunk, noiseChunk, rule, biomes);
    }

    @Inject(method = "generateCarvers", at = @At("HEAD"), cancellable = true)
    private void greatsea$noCaves(
            ChunkAccess chunk,
            Blender blender,
            NoiseChunk noiseChunk,
            RandomState noise,
            BiomeManager biomeManager,
            WorldGenRegion region,
            MaterialRule materialRule,
            CallbackInfo ci) {
        if (greatsea$handles(chunk)) ci.cancel();
    }

    @Inject(method = "getBaseHeight", at = @At("RETURN"), cancellable = true)
    private void greatsea$height(
            int x,
            int z,
            Heightmap.Types type,
            LevelHeightAccessor world,
            RandomState noise,
            CallbackInfoReturnable<Integer> cir) {
        if (!SeaGeneration.supported((NoiseBasedChunkGenerator) (Object) this) || !SeaTerrain.contains(GreatSea.CONFIG, x, z))
            return;
        long seed = ((SeedAccess) (Object) noise).greatsea$seed();
        SeaConfig c = GreatSea.CONFIG;
        boolean ocean = SeaTerrain.deepFloor(c, seed, x, z);
        double profile = SeaTerrain.height(
                c,
                seed,
                x,
                z,
                cir.getReturnValue() - 1,
                ocean ? VanillaOceanTerrain.floorHeight(c, seed, x, z) : SeaTerrain.floorBaseline(c));
        int top = (int) Math.round(profile);
        boolean wet = SeaTerrain.shoreDistance(GreatSea.CONFIG, seed, x, z) >= GreatSea.CONFIG.beachWidth;
        if (!wet) {
            int originalTop = cir.getReturnValue() - 1;
            int ceiling = (int) Math.round(MainlandJoin.ceiling(c, originalTop, profile));
            if (originalTop <= ceiling) top = Math.max(top, originalTop);
            else if (top < ceiling) {
                var original = SeaGeneration.nativeQuery(
                        () -> ((NoiseBasedChunkGenerator) (Object) this).getBaseColumn(x, z, world, noise));
                for (int y = ceiling; y > top; y--) {
                    if (type.isOpaque().test(original.getBlock(y))) {
                        top = y;
                        break;
                    }
                }
            }
        }
        if (wet
                && (type == Heightmap.Types.WORLD_SURFACE
                        || type == Heightmap.Types.WORLD_SURFACE_WG
                        || type == Heightmap.Types.MOTION_BLOCKING
                        || type == Heightmap.Types.MOTION_BLOCKING_NO_LEAVES))
            top = Math.max(top, GreatSea.CONFIG.seaLevel - 1);
        cir.setReturnValue(top + 1);
    }

    @Inject(method = "getBaseColumn", at = @At("RETURN"), cancellable = true)
    private void greatsea$column(
            int x, int z, LevelHeightAccessor world, RandomState noise, CallbackInfoReturnable<NoiseColumn> cir) {
        if (!SeaGeneration.supported((NoiseBasedChunkGenerator) (Object) this) || !SeaTerrain.contains(GreatSea.CONFIG, x, z))
            return;
        long seed = ((SeedAccess) (Object) noise).greatsea$seed();
        int bottom = world.getMinY(), old = bottom;
        for (int y = bottom + world.getHeight() - 1; y >= bottom; y--) {
            if (cir.getReturnValue().getBlock(y).isSolid()) {
                old = y;
                break;
            }
        }
        SeaConfig c = GreatSea.CONFIG;
        boolean ocean = SeaTerrain.deepFloor(c, seed, x, z);
        boolean gravel = ocean && OceanFloorMaterials.gravel(c, seed, x, z);
        double profile = SeaTerrain.height(
                c, seed, x, z, old, ocean ? VanillaOceanTerrain.floorHeight(c, seed, x, z) : SeaTerrain.floorBaseline(c));
        int top = (int) Math.round(profile);
        int ceiling = (int) Math.round(MainlandJoin.ceiling(c, old, profile));
        boolean dry = SeaTerrain.shoreDistance(GreatSea.CONFIG, seed, x, z) < GreatSea.CONFIG.beachWidth;
        BlockState[] states = new BlockState[world.getHeight()];
        for (int i = 0; i < states.length; i++) {
            int y = i + bottom;
            states[i] = dry && y > top
                    ? (y <= ceiling ? cir.getReturnValue().getBlock(y) : Blocks.AIR.defaultBlockState())
                    : ocean
                            ? VanillaOceanTerrain.state(c, seed, x, y, z, top, bottom, gravel)
                            : SeaGeneration.state(seed, x, y, z, top, bottom);
        }
        cir.setReturnValue(new NoiseColumn(bottom, states));
    }
}
