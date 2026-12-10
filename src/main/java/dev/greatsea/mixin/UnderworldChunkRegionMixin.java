package dev.greatsea.mixin;

import dev.greatsea.UnstableNether;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla Nether features and structures cannot spill into the void gap or Underworld. */
@Mixin(WorldGenRegion.class)
public abstract class UnderworldChunkRegionMixin {
    @Inject(method = "setBlock", at = @At("HEAD"), cancellable = true)
    private void greatsea$protectUnderworld(
            BlockPos pos, BlockState state, int flags, int maxUpdateDepth, CallbackInfoReturnable<Boolean> cir) {
        if (pos.getY() < 0 && UnstableNether.supported(((WorldGenRegion) (Object) this).getLevel()))
            cir.setReturnValue(false);
    }
}
