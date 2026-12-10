package dev.greatsea.mixin;

import dev.greatsea.UnderworldProtection;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Covers blocks that handle placement/mutation directly, before the item-use branch. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class UnderworldBlockActivationMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void greatsea$rejectUnderworldMutation(
            ItemStack stack,
            Level world,
            Player player,
            InteractionHand hand,
            BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (UnderworldProtection.protectedPlayer(player)
                && UnderworldProtection.changesBlockActivation(stack, ((BlockState) (Object) this).getBlock()))
            cir.setReturnValue(InteractionResult.FAIL);
    }
}
