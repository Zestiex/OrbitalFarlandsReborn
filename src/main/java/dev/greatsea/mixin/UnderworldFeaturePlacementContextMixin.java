package dev.greatsea.mixin;

import dev.greatsea.UnstableNether;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Multilayer Nether features keep their original Y=0 lower scan boundary. */
@Mixin(PlacementContext.class)
public abstract class UnderworldFeaturePlacementContextMixin {
    @Inject(method = "getMinY", at = @At("HEAD"), cancellable = true)
    private void greatsea$nativeFeatureBottom(CallbackInfoReturnable<Integer> cir) {
        if (UnstableNether.supported(((PlacementContext) (Object) this).generator())) cir.setReturnValue(0);
    }
}
