package dev.greatsea.mixin;

import dev.greatsea.UnderworldEntry;
import dev.greatsea.UnstableNether;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class UnderworldLivingEntityMixin {
    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void greatsea$netherFloorEntry(
            double fallDistance, float multiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (entity instanceof ServerPlayer
                && entity.level() instanceof ServerLevel world
                && UnstableNether.supported(world)
                && UnderworldEntry.protectsLanding(entity.getY(), fallDistance)) {
            entity.resetFallDistance();
            cir.setReturnValue(false);
        }
    }
}
