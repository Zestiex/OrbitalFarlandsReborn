package dev.greatsea.mixin;

import dev.greatsea.UnstableWorldGen;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class UnstableNoiseChunkGeneratorMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void greatsea$rememberWorldType(
            BiomeSource biomes, Holder<NoiseGeneratorSettings> settings, CallbackInfo ci) {
        UnstableWorldGen.register(settings);
    }
}
