package dev.greatsea.mixin;

import dev.greatsea.MistEffects;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clamps effective view distance for vanilla clients inside Mist so real fog attenuation applies. */
@Mixin(ServerPlayer.class)
public abstract class MistViewDistanceMixin {
    @Inject(method = "requestedViewDistance", at = @At("RETURN"), cancellable = true)
    private void mist$clampViewDistance(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(MistEffects.clampedViewDistance((ServerPlayer) (Object) this, cir.getReturnValue()));
    }
}
