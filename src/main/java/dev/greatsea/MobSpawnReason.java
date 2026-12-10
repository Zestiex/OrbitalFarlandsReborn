package dev.greatsea;

import net.minecraft.world.entity.EntitySpawnReason;

public interface MobSpawnReason {
    EntitySpawnReason unstableterrain$reason();
    void unstableterrain$reason(EntitySpawnReason reason);
}
