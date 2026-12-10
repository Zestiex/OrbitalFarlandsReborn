package dev.greatsea.mixin;

import dev.greatsea.FarlandsMechanics;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Refuse the flight use before consuming a rocket; decorative fireworks remain usable. */
@Mixin(FireworkRocketItem.class)
public abstract class FarlandsFireworkItemMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void greatsea$disableDeepFarlandsBoost(
            Level world, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (player.isFallFlying() && FarlandsMechanics.fireworksDisabled(player))
            cir.setReturnValue(InteractionResult.FAIL);
    }
}
