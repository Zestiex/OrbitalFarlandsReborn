package dev.greatsea.mixin;

import dev.greatsea.OrbitalRuntime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownEnderpearl.class)
public abstract class OrbitalPearlMixin {
    @Inject(method = "onHit", at = @At("HEAD"))
    private void unstableterrain$pearl(HitResult hit, CallbackInfo callback) {
        if (((ThrownEnderpearl) (Object) this).getOwner() instanceof ServerPlayer player)
            OrbitalRuntime.beforePull(player);
    }
}
