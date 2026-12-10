package dev.greatsea.mixin;

import dev.greatsea.SeedAccess;
import dev.greatsea.UnderworldTerrain;
import dev.greatsea.UnstableNether;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class UnderworldNoiseChunkGeneratorMixin {
    @Inject(method = "buildSurface", at = @At("RETURN"))
    private void greatsea$underworldSurface(
            ChunkAccess chunk,
            NoiseChunk noiseChunk,
            RandomState noise,
            BiomeManager biomeManager,
            Set<Holder<Biome>> possibleBiomes,
            MaterialRule materialRule,
            CallbackInfo ci) {
        if (UnstableNether.supported((NoiseBasedChunkGenerator) (Object) this))
            UnderworldTerrain.fill(chunk, ((SeedAccess) (Object) noise).greatsea$seed());
    }

    @Inject(method = "getBaseColumn", at = @At("RETURN"), cancellable = true)
    private void greatsea$underworldColumn(
            int x, int z, LevelHeightAccessor world, RandomState noise, CallbackInfoReturnable<NoiseColumn> cir) {
        if (!UnstableNether.supported((NoiseBasedChunkGenerator) (Object) this)) return;
        long seed = ((SeedAccess) (Object) noise).greatsea$seed();
        int bottom = world.getMinY();
        BlockState[] states = new BlockState[world.getHeight()];
        for (int i = 0; i < states.length; i++) {
            int y = bottom + i;
            states[i] = y < 0 ? UnderworldTerrain.state(seed, x, y, z) : cir.getReturnValue().getBlock(y);
        }
        cir.setReturnValue(new NoiseColumn(bottom, states));
    }
}
