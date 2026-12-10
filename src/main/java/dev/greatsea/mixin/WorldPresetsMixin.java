package dev.greatsea.mixin;

import dev.greatsea.UnstableWorldGen;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep the native World Type recognition when opening a saved Unstable world. */
@Mixin(WorldPresets.class)
public abstract class WorldPresetsMixin {
    @Inject(method = "fromSettings", at = @At("HEAD"), cancellable = true)
    private static void greatsea$recognizeSavedWorld(
            WorldDimensions dimensions, CallbackInfoReturnable<Optional<ResourceKey<WorldPreset>>> cir) {
        if (UnstableWorldGen.isUnstable(dimensions.overworld()))
            cir.setReturnValue(Optional.of(UnstableWorldGen.PRESET));
    }
}
