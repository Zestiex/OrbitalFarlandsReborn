package dev.greatsea.mixin;

import dev.greatsea.FarlandsWorld;
import dev.greatsea.RandomStateAccess;
import dev.greatsea.VanillaSkylands;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class SkylandsWorldMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void unstableterrain$skylands(CallbackInfo ci) {
        var world = (ServerLevel) (Object) this;
        if (!FarlandsWorld.supported(world)) return;
        var registries = world.registryAccess();
        var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.FLOATING_ISLANDS);
        var noises = ((RandomStateAccess) (Object) world.getChunkSource().randomState()).greatsea$noises();
        VanillaSkylands.register(world.getSeed(), RandomState.create(noises, world.getSeed(), settings.value()));
    }
}
