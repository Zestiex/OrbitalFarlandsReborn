package dev.greatsea.mixin;

import dev.greatsea.MobSpawnReason;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobSpawnReasonMixin implements MobSpawnReason {
    @Unique private EntitySpawnReason unstableterrain$spawnReason = EntitySpawnReason.CHUNK_GENERATION;

    @Override
    public EntitySpawnReason unstableterrain$reason() {
        return unstableterrain$spawnReason;
    }

    @Override
    public void unstableterrain$reason(EntitySpawnReason reason) {
        unstableterrain$spawnReason = reason;
    }

    @Inject(method = "finalizeSpawn", at = @At("HEAD"))
    private void unstableterrain$initialize(
            ServerLevelAccessor world,
            DifficultyInstance difficulty,
            EntitySpawnReason reason,
            SpawnGroupData data,
            CallbackInfoReturnable<SpawnGroupData> cir) {
        unstableterrain$spawnReason = reason;
    }
}
