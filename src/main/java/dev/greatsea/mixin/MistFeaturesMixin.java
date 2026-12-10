package dev.greatsea.mixin;

import dev.greatsea.MistTerrain;
import dev.greatsea.UnstableWorldGen;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkGenerator.class)
public abstract class MistFeaturesMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void mist$snow(WorldGenLevel world, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (UnstableWorldGen.isUnstable((ChunkGenerator) (Object) this)) MistTerrain.finish(chunk, world);
    }
}
