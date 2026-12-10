package dev.greatsea.mixin;

import dev.greatsea.GeneratedIcePolicy;
import dev.greatsea.MistTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents native surface/weather freezing after ice-free chunks have finished generating. */
@Mixin(Biome.class)
public abstract class BiomeIceGenerationMixin {
    @Inject(method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$noBiomeIce(
            LevelReader world, BlockPos pos, boolean adjacentWater, CallbackInfoReturnable<Boolean> cir) {
        if (MistTerrain.preservesIce(world, pos)) return;
        if (GeneratedIcePolicy.supported(world)) cir.setReturnValue(false);
    }
}
