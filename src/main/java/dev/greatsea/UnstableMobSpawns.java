package dev.greatsea;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;

/** Controls creature admission in all dimensions of an Unstable world. */
public final class UnstableMobSpawns {
    public static final int DENOMINATOR = 10_000;
    static final boolean VERIFY = Boolean.getBoolean("unstableterrain.verifyOrbitals");
    static long verificationRolls;

    private UnstableMobSpawns() {}

    public static boolean supported(ServerLevel world) {
        var overworld = world.getServer().overworld();
        return overworld != null && UnstableWorldGen.isUnstable(overworld.getChunkSource().getGenerator());
    }

    public static boolean allow(ServerLevel world, Entity entity) {
        if (GameplaySettings.Rule.MOB_SPAWNING.enabled() || !(entity instanceof Mob)
                || OrbitalRuntime.controlMob(entity.entityTags()) || !supported(world)) {
            return true;
        }
        if (VERIFY) verificationRolls++;
        return false;
    }

    public static boolean natural(EntitySpawnReason reason) {
        return reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION;
    }
}
