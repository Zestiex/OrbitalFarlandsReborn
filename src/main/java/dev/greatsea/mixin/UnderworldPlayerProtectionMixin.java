package dev.greatsea.mixin;

import dev.greatsea.UnderworldProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Restricts modifying blocks or using block-altering items when protected in the Underworld. */
@Mixin(Player.class)
public abstract class UnderworldPlayerProtectionMixin {
    @Inject(method = "mayBuild", at = @At("HEAD"), cancellable = true)
    private void greatsea$underworldBuilding(CallbackInfoReturnable<Boolean> cir) {
        if (UnderworldProtection.protectedPlayer((Player) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "mayUseItemAt", at = @At("HEAD"), cancellable = true)
    private void greatsea$underworldPlacement(
            BlockPos pos, Direction side, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (UnderworldProtection.protectedPlayer((Player) (Object) this)) cir.setReturnValue(false);
    }
}
