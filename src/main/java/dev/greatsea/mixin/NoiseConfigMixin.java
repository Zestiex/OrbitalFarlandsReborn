package dev.greatsea.mixin;

import dev.greatsea.RandomStateAccess;
import dev.greatsea.SeaBiomeContext;
import dev.greatsea.SeaGeneration;
import dev.greatsea.SeedAccess;
import dev.greatsea.UnstableWorldGen;
import dev.greatsea.VanillaOceanTerrain;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RandomState.class)
public abstract class NoiseConfigMixin implements SeedAccess, RandomStateAccess {
    @Shadow @Final private long seed;
    @Shadow @Final private NoiseRouter router;
    @Shadow @Final private HolderGetter<NormalNoise> noises;

    @Unique private boolean greatsea$unstable;

    @Inject(
            method = "create(Lnet/minecraft/core/HolderGetter;JLnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;)Lnet/minecraft/world/level/levelgen/RandomState;",
            at = @At("RETURN"))
    private static void greatsea$onCreate(
            HolderGetter<NormalNoise> noises,
            long seed,
            NoiseGeneratorSettings settings,
            CallbackInfoReturnable<RandomState> cir) {
        RandomState created = cir.getReturnValue();
        ((SeedAccess) (Object) created).greatsea$setUnstable(UnstableWorldGen.isUnstable(settings));
        VanillaOceanTerrain.register(seed, created);
        SeaGeneration.registerSurface(seed, created);
    }

    @Inject(method = "createClimateSampler", at = @At("RETURN"))
    private void greatsea$onCreateSampler(
            SamplerContext context, CallbackInfoReturnable<Climate.Sampler> cir) {
        SeaBiomeContext.register(cir.getReturnValue(), this.seed, this.greatsea$unstable);
    }

    @Override
    public long greatsea$seed() {
        return this.seed;
    }

    @Override
    public boolean greatsea$unstable() {
        return this.greatsea$unstable;
    }

    @Override
    public void greatsea$setUnstable(boolean unstable) {
        this.greatsea$unstable = unstable;
    }

    @Override
    public NoiseRouter greatsea$router() {
        return this.router;
    }

    @Override
    public HolderGetter<NormalNoise> greatsea$noises() {
        return this.noises;
    }
}
