package dev.greatsea.mixin;

import dev.greatsea.AmplifiedTerrain;
import dev.greatsea.OceanStructures;
import dev.greatsea.SeaDecoration;
import dev.greatsea.SeaGeneration;
import dev.greatsea.SeedAccess;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
    @Inject(method = "createBiomes", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$amplifiedBiomes(
            RandomState noise,
            Blender blender,
            StructureManager structures,
            ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if ((Object) this instanceof NoiseBasedChunkGenerator generator && AmplifiedTerrain.contains(chunk)) {
            var d = AmplifiedTerrain.delegate(generator, noise);
            if (d != null) cir.setReturnValue(d.generator().createBiomes(d.noise(), blender, structures, chunk));
        }
    }

    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"), cancellable = true)
    private void greatsea$features(
            WorldGenLevel world, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (SeaGeneration.supported((ChunkGenerator) (Object) this) && SeaGeneration.intersects(chunk)) {
            OceanStructures.generate((ChunkGenerator) (Object) this, world, chunk, structures);
            // Retained mainland keeps its ordinary trees and other biome features. Writes
            // onto the sandy embankment are filtered by ChunkRegionMixin.
            if (OceanStructures.needsNativeFeatures(chunk)) return;
            SeaDecoration.decorate(chunk, world);
            ci.cancel();
        }
    }

    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void greatsea$afterNativeFeatures(
            WorldGenLevel world, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (SeaGeneration.supported((ChunkGenerator) (Object) this) && SeaGeneration.intersects(chunk))
            SeaDecoration.decorate(chunk, world);
    }

    @Inject(method = "createStructures", at = @At("HEAD"), cancellable = true)
    private void greatsea$shoreStructures(
            RegistryAccess registries,
            ChunkGeneratorStructureState placement,
            StructureManager structures,
            ChunkAccess chunk,
            StructureTemplateManager templates,
            ResourceKey<Level> dimension,
            CallbackInfo ci) {
        long seed = ((SeedAccess) (Object) placement.randomState()).greatsea$seed();
        if (dimension.equals(Level.OVERWORLD)
                && SeaGeneration.supported((ChunkGenerator) (Object) this)
                && SeaGeneration.intersects(chunk)
                && !OceanStructures.offshore(seed, chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ()))
            ci.cancel();
    }

    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void greatsea$oceanStarts(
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
        if (!dimension.equals(Level.OVERWORLD)
                || !SeaGeneration.supported((ChunkGenerator) (Object) this)
                || !SeaGeneration.intersects(chunk)) return;
        if (!OceanStructures.offshore(seed, pos.getMiddleBlockX(), pos.getMiddleBlockZ())
                || !OceanStructures.oceanType(entry.structure().value())
                || !entry.structure()
                        .unwrapKey()
                        .map(key -> OceanStructures.acceptsStart(seed, key, pos))
                        .orElse(true)) {
            cir.setReturnValue(false);
        } else if (entry.structure().value() instanceof OceanMonumentStructure) {
            cir.setReturnValue(OceanStructures.createMonumentStart(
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
        }
    }
}
