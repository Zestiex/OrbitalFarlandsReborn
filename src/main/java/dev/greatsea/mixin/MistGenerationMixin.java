package dev.greatsea.mixin;

import dev.greatsea.MistRegion;
import dev.greatsea.MistTerrain;
import dev.greatsea.SeedAccess;
import dev.greatsea.UnstableWorldGen;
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
public abstract class MistGenerationMixin {
    @Inject(method = "buildTerrain", at = @At("RETURN"), cancellable = true)
    private void mist$freeze(
            ChunkAccess chunk,
            Blender blender,
            RandomState noise,
            StructureManager structures,
            BiomeManager biomeManager,
            WorldGenRegion region,
            Set<Holder<Biome>> possibleBiomes,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (!UnstableWorldGen.isUnstable((NoiseBasedChunkGenerator) (Object) this)
                || !MistRegion.intersects(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ())) return;
        long seed = ((SeedAccess) (Object) noise).greatsea$seed();
        cir.setReturnValue(cir.getReturnValue().thenApply(c -> MistTerrain.freeze(c, seed)));
    }

    @Inject(method = "getBaseColumn", at = @At("RETURN"), cancellable = true)
    private void mist$column(
            int x, int z, LevelHeightAccessor world, RandomState noise, CallbackInfoReturnable<NoiseColumn> cir) {
        if (!UnstableWorldGen.isUnstable((NoiseBasedChunkGenerator) (Object) this)
                || !MistRegion.frost(((SeedAccess) (Object) noise).greatsea$seed(), x, z)) return;
        cir.setReturnValue(MistTerrain.column(cir.getReturnValue(), world.getMinY(), world.getHeight()));
    }

    @Inject(method = "getBaseHeight", at = @At("RETURN"), cancellable = true)
    private void mist$height(
            int x,
            int z,
            Heightmap.Types type,
            LevelHeightAccessor world,
            RandomState noise,
            CallbackInfoReturnable<Integer> cir) {
        if (type != Heightmap.Types.OCEAN_FLOOR && type != Heightmap.Types.OCEAN_FLOOR_WG) return;
        var g = (NoiseBasedChunkGenerator) (Object) this;
        if (!UnstableWorldGen.isUnstable(g) || !MistRegion.frost(((SeedAccess) (Object) noise).greatsea$seed(), x, z))
            return;
        var col = g.getBaseColumn(x, z, world, noise);
        for (int y = world.getMaxY(); y >= world.getMinY(); y--) {
            if (type.isOpaque().test(col.getBlock(y))) {
                cir.setReturnValue(y + 1);
                return;
            }
        }
    }
}
