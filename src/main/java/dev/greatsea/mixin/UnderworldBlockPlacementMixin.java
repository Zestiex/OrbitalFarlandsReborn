package dev.greatsea.mixin;

import dev.greatsea.UnderworldProtection;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reject placement before CanPlaceOn components or custom block placement logic. */
@Mixin(BlockItem.class)
public abstract class UnderworldBlockPlacementMixin {
    @Inject(
            method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"),
            cancellable = true)
    private void greatsea$rejectUnderworldPlacement(
            BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (UnderworldProtection.protectedPlayer(context.getPlayer())) cir.setReturnValue(InteractionResult.FAIL);
    }
}
