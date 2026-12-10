package dev.greatsea;

import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** Exposes the seeded router and noise lookup inside MC 26.3 RandomState without reflection. */
public interface RandomStateAccess {
    NoiseRouter greatsea$router();
    HolderGetter<NormalNoise> greatsea$noises();
}
