package dev.greatsea.mixin;

import dev.greatsea.FarlandsMechanics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** An already-active rocket also loses its boost when crossing into the deep region. */
@Mixin(FireworkRocketEntity.class)
public abstract class FarlandsFireworkEntityMixin {
    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void greatsea$skipDeepFarlandsAcceleration(LivingEntity shooter, Vec3 velocity) {
        if (!(shooter instanceof Player player) || !FarlandsMechanics.fireworksDisabled(player))
            shooter.setDeltaMovement(velocity);
    }
}
