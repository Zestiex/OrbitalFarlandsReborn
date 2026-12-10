package dev.greatsea.mixin;

import dev.greatsea.AmplifiedTerrain;
import dev.greatsea.RandomStateAccess;
import dev.greatsea.SeedAccess;
import dev.greatsea.UnstableWorldGen;
import dev.greatsea.VanillaSkylands;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Register before any biome/noise generation, including chunks loaded at startup. */
@Mixin(ServerChunkCache.class)
public abstract class AmplifiedServerChunkManagerMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void unstableterrain$registerAmplified(CallbackInfo ci) {
        var manager = (ServerChunkCache) (Object) this;
        if (UnstableWorldGen.isUnstable(manager.getGenerator())) {
            var noise = manager.randomState();
            long seed = ((SeedAccess) (Object) noise).greatsea$seed();
            AmplifiedTerrain.register(noise, level.registryAccess(), seed);
            var floating = level.registryAccess()
                    .lookupOrThrow(Registries.NOISE_SETTINGS)
                    .getOrThrow(NoiseGeneratorSettings.FLOATING_ISLANDS);
            VanillaSkylands.register(
                    seed,
                    RandomState.create(((RandomStateAccess) (Object) noise).greatsea$noises(), seed, floating.value()));
        }
    }
}
