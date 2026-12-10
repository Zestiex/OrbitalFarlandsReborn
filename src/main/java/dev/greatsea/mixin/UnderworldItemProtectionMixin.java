package dev.greatsea.mixin;

import dev.greatsea.UnderworldProtection;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native container/block activation occurs before useOn, and remains usable. */
@Mixin(ItemStack.class)
public abstract class UnderworldItemProtectionMixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void greatsea$rejectUnderworldBlockItems(
            UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (UnderworldProtection.protectedPlayer(context.getPlayer())
                && UnderworldProtection.changesBlocks(((ItemStack) (Object) this).getItem()))
            cir.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void greatsea$rejectUnderworldBucketUse(
            Level world, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (UnderworldProtection.protectedPlayer(player)
                && UnderworldProtection.changesBlocks(((ItemStack) (Object) this).getItem()))
            cir.setReturnValue(InteractionResult.FAIL);
    }
}
