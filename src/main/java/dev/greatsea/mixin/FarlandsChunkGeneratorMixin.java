package dev.greatsea.mixin;

import dev.greatsea.FarlandsDecoration;
import dev.greatsea.FarlandsGeneration;
import dev.greatsea.FarlandsStructures;
import dev.greatsea.FarlandsWorld;
import dev.greatsea.SeedAccess;
import dev.greatsea.SpokelandsTerrain;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkGenerator.class)
public abstract class FarlandsChunkGeneratorMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$features(
            WorldGenLevel world, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (FarlandsWorld.supported(world.getLevel()) && FarlandsGeneration.intersects(chunk)) {
            FarlandsStructures.generate((ChunkGenerator) (Object) this, world, chunk, structures);
            FarlandsDecoration.decorate(chunk, world);
            ci.cancel();
        }
    }

    @Inject(method = "createStructures", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$structure(
            RegistryAccess registries,
            ChunkGeneratorStructureState placement,
            StructureManager structures,
            ChunkAccess chunk,
            StructureTemplateManager templates,
            ResourceKey<Level> dimension,
            CallbackInfo ci) {
        if (dimension.equals(Level.OVERWORLD)
                && FarlandsWorld.supported((ChunkGenerator) (Object) this)
                && FarlandsGeneration.intersects(chunk)
                && !FarlandsStructures.enabled(
                        chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ())) ci.cancel();
    }

    @Inject(method = "createStructures", at = @At("RETURN"))
    private void unstableterrain$buriedTrials(
            RegistryAccess registries,
            ChunkGeneratorStructureState placement,
            StructureManager structures,
            ChunkAccess chunk,
            StructureTemplateManager templates,
            ResourceKey<Level> dimension,
            CallbackInfo ci) {
        if (dimension.equals(Level.OVERWORLD) && FarlandsWorld.supported((ChunkGenerator) (Object) this))
            FarlandsStructures.prepareTrials(
                    chunk,
                    ((SeedAccess) (Object) placement.randomState()).greatsea$seed(),
                    registries.lookupOrThrow(Registries.STRUCTURE));
    }

    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$allowed(
            StructureSet.StructureSelectionEntry entry,
            StructureManager structures,
            RegistryAccess registries,
            RandomState noise,
            StructureTemplateManager templates,
            long seed,
            ChunkAccess chunk,
            ChunkPos pos,
            ResourceKey<Level> dimension,
            Climate.Sampler sampler,
            CallbackInfoReturnable<Boolean> cir) {
        if (dimension.equals(Level.OVERWORLD)
                && FarlandsWorld.supported((ChunkGenerator) (Object) this)
                && SpokelandsTerrain.contains(pos.getMiddleBlockX(), pos.getMiddleBlockZ())) {
            if (entry.structure()
                    .unwrapKey()
                    .map(key -> FarlandsStructures.accepts(key, pos.getMiddleBlockX(), pos.getMiddleBlockZ())
                            && key.identifier().getPath().startsWith("mineshaft"))
                    .orElse(false)) {
                cir.setReturnValue(FarlandsStructures.createSpokeMines(
                        entry,
                        structures,
                        registries,
                        noise,
                        sampler,
                        templates,
                        seed,
                        chunk,
                        pos,
                        dimension,
                        (ChunkGenerator) (Object) this));
                return;
            }
        }
        if (dimension.equals(Level.OVERWORLD)
                && FarlandsWorld.supported((ChunkGenerator) (Object) this)
                && entry.structure()
                        .unwrapKey()
                        .map(key -> key.identifier().getPath().equals("trial_chambers"))
                        .orElse(false)
                && !FarlandsStructures.trialAllowed(pos.getMiddleBlockX(), pos.getMiddleBlockZ())) {
            cir.setReturnValue(false);
            return;
        }
        if (dimension.equals(Level.OVERWORLD)
                && FarlandsWorld.supported((ChunkGenerator) (Object) this)
                && FarlandsGeneration.intersects(chunk)) {
            if (entry.structure()
                    .unwrapKey()
                    .map(key -> !FarlandsStructures.accepts(key, pos.getMiddleBlockX(), pos.getMiddleBlockZ()))
                    .orElse(false)) cir.setReturnValue(false);
        }
    }
}
