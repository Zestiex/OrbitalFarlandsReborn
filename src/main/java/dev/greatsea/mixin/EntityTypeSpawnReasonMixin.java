package dev.greatsea.mixin;

import dev.greatsea.MobSpawnReason;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityType.class)
public abstract class EntityTypeSpawnReasonMixin {
    @Inject(
            method = "create(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/EntitySpawnReason;)Lnet/minecraft/world/entity/Entity;",
            at = @At("RETURN"))
    private void unstableterrain$created(
            Level world, EntitySpawnReason reason, CallbackInfoReturnable<Entity> cir) {
        if (cir.getReturnValue() instanceof MobSpawnReason mob) mob.unstableterrain$reason(reason);
    }
}
