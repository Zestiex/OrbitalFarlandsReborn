package dev.greatsea;

import dev.greatsea.mixin.MonumentBaseAccessor;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import net.minecraft.world.level.levelgen.structure.structures.OceanRuinStructure;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Uses vanilla structure starts, references, templates, processors and loot tables. */
public final class OceanStructures {
    private static final ThreadLocal<Boolean> STRUCTURE_PASS = ThreadLocal.withInitial(() -> false);

    private OceanStructures() {}

    public static boolean inStructurePass() {
        return STRUCTURE_PASS.get();
    }

    public static boolean oceanType(Structure structure) {
        return structure instanceof ShipwreckStructure || structure instanceof OceanRuinStructure ||
                structure instanceof OceanMonumentStructure;
    }

    public static boolean acceptsStart(long seed, ResourceKey<Structure> key, ChunkPos pos) {
        return !key.identifier().getNamespace().equals("minecraft") ||
                OceanStructureDensity.accepts(seed, key.identifier().getPath(), pos.x(), pos.z());
    }

    /** Whole monuments and ruin clusters fit beyond the foot of the underwater slope. */
    public static boolean offshore(long seed, int x, int z) {
        SeaConfig c = GreatSea.CONFIG;
        return SeaTerrain.contains(c, x, z) &&
                SeaTerrain.shoreDistance(c, seed, x, z) >= c.beachWidth + c.underwaterSlopeWidth + 128;
    }

    public static boolean needsNativeFeatures(ChunkAccess chunk) {
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                if (!SeaTerrain.contains(GreatSea.CONFIG, x + dx, z + dz) ||
                        SeaGeneration.preservesMainland(chunk, x + dx, z + dz)) return true;
            }
        }
        return false;
    }

    /** Vanilla monuments normally require deep-ocean biomes; this sea is physically deep
     * even where its deliberately uniform water colour uses the warm-ocean biome. */
    public static boolean createMonumentStart(StructureSet.StructureSelectionEntry entry, StructureManager structures,
            RegistryAccess registries, RandomState noise, Climate.Sampler sampler, StructureTemplateManager templates, long seed,
            ChunkAccess chunk, ChunkPos pos, ResourceKey<Level> dimension, ChunkGenerator generator) {
        Structure structure = entry.structure().value();
        StructureStart previous = structures.getStartForStructure(structure, chunk);
        int references = previous == null ? 0 : previous.getReferences();
        StructureStart start = structure.generate(entry.structure(), dimension, registries, generator,
                generator.getBiomeSource(), sampler, noise, templates, seed, pos, references, chunk,
                biome -> biome.is(Biomes.WARM_OCEAN) || biome.is(Biomes.LUKEWARM_OCEAN) ||
                        biome.is(Biomes.OCEAN) || biome.is(Biomes.COLD_OCEAN) || biome.is(Biomes.FROZEN_OCEAN) ||
                        biome.is(Biomes.DEEP_LUKEWARM_OCEAN) || biome.is(Biomes.DEEP_OCEAN) ||
                        biome.is(Biomes.DEEP_COLD_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN));
        if (!start.isValid()) return false;
        int floor = generator.getBaseHeight(pos.getMiddleBlockX(), pos.getMiddleBlockZ(), Heightmap.Types.OCEAN_FLOOR_WG, chunk, noise) - 1;
        for (StructurePiece piece : start.getPieces()) {
            moveMonument(piece, floor - 5 - piece.getBoundingBox().minY());
        }
        structures.setStartForStructure(structure, start, chunk);
        return true;
    }

    public static void moveMonument(StructurePiece piece, int dy) {
        if (dy == 0) return;
        piece.move(0, dy, 0);
        if (piece instanceof OceanMonumentPieces.MonumentBuilding building) {
            for (StructurePiece room : ((MonumentBaseAccessor) building).greatsea$getChildren()) {
                room.move(0, dy, 0);
            }
        }
    }

    /** The structure portion of vanilla applyBiomeDecoration, with the same decorator seeds and chunk clipping. */
    public static void generate(ChunkGenerator generator, WorldGenLevel world, ChunkAccess chunk, StructureManager structures) {
        if (!structures.shouldGenerateStructures()) return;
        ChunkPos pos = chunk.getPos();
        var registry = world.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        List<Structure> all = registry.stream().toList();
        WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(0L));
        long populationSeed = random.setDecorationSeed(world.getSeed(), pos.getMinBlockX(), pos.getMinBlockZ());
        BoundingBox box = new BoundingBox(pos.getMinBlockX(), chunk.getMinY() + 1, pos.getMinBlockZ(),
                pos.getMaxBlockX(), chunk.getMaxY(), pos.getMaxBlockZ());
        boolean previous = STRUCTURE_PASS.get();
        STRUCTURE_PASS.set(true);
        try {
            for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
                int index = 0;
                for (Structure structure : all) {
                    if (structure.step() != step) continue;
                    int decoratorIndex = index++;
                    if (!oceanType(structure)) continue;
                    random.setFeatureSeed(populationSeed, decoratorIndex, step.ordinal());
                    world.setCurrentlyGenerating(() -> String.valueOf(registry.getId(structure)));
                    for (StructureStart start : structures.startsForStructure(pos.x(), pos.z(), structure)) {
                        ChunkPos startPos = start.getChunkPos();
                        if (offshore(world.getSeed(), startPos.getMiddleBlockX(), startPos.getMiddleBlockZ())) {
                            start.placeInChunk(world, structures, generator, random, box, pos);
                        }
                    }
                }
            }
        } finally {
            world.setCurrentlyGenerating(null);
            STRUCTURE_PASS.set(previous);
        }
    }
}
