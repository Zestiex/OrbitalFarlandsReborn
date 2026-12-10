package dev.greatsea;

import java.lang.reflect.Proxy;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Native structure starts and loot, placed against the actual sky/Farlands density. */
public final class FarlandsStructures {
    private static final ThreadLocal<Boolean> PLACING = ThreadLocal.withInitial(() -> false);

    private FarlandsStructures() {}

    public static boolean placing() {
        return PLACING.get();
    }

    public static boolean enabled(int x, int z) {
        if (!FarlandsWorld.contains(x, z)) return false;
        if (SpokelandsTerrain.contains(x, z)) return SpokelandsTerrain.region(x, z) == SpokelandsTerrain.Region.RED_PLAINS;
        return FarlandsTerrain.stage(x, z) == FarlandsTerrain.Stage.FLOATING ||
                FarlandsTerrain.stage(x, z) == FarlandsTerrain.Stage.CORRUPTED;
    }

    public static boolean accepts(ResourceKey<Structure> key, int x, int z) {
        if (!enabled(x, z)) return false;
        String path = key.identifier().getPath();
        if (SpokelandsTerrain.contains(x, z)) return path.equals("mineshaft");
        if (FarlandsTerrain.stage(x, z) != FarlandsTerrain.Stage.FLOATING) return path.equals("trial_chambers");
        return !path.equals("monument") && !path.contains("ocean") && !path.contains("shipwreck") &&
                !path.contains("buried_treasure") && !path.contains("nether") && !path.contains("bastion") &&
                !path.contains("fortress") && !path.contains("end_city");
    }

    public static boolean trialAllowed(int x, int z) {
        return MistRegion.contains(x, z) || (FarlandsWorld.contains(x, z) && !SpokelandsTerrain.contains(x, z) &&
                (FarlandsTerrain.stage(x, z) == FarlandsTerrain.Stage.FLOATING ||
                 FarlandsTerrain.stage(x, z) == FarlandsTerrain.Stage.CORRUPTED));
    }

    public static boolean spokeMineSelected(long seed, int chunkX, int chunkZ) {
        return SeaTerrain.unit(SeaTerrain.hash(seed + 18432, chunkX, chunkZ)) < .10;
    }

    public static int spokeMineShift(long seed, int x, int z, int minY, int maxY) {
        int target = SpokelandsTerrain.ground(seed, x, z) + 140;
        return Math.min(target - (minY + maxY) / 2, 315 - maxY);
    }

    public static boolean createSpokeMines(StructureSet.StructureSelectionEntry entry, StructureManager structures,
            RegistryAccess registries, RandomState noise, Climate.Sampler sampler, StructureTemplateManager templates,
            long seed, ChunkAccess chunk, ChunkPos pos, ResourceKey<Level> dimension, ChunkGenerator generator) {
        if (!spokeMineSelected(seed, pos.x(), pos.z())) return false;
        var structure = entry.structure().value();
        var previous = structures.getStartForStructure(structure, chunk);
        var start = structure.generate(entry.structure(), dimension, registries, generator, generator.getBiomeSource(),
                sampler, noise, templates, seed, pos, previous == null ? 0 : previous.getReferences(), chunk, biome -> true);
        if (!start.isValid()) return false;
        structures.setStartForStructure(structure, start, chunk);
        return true;
    }

    /** Reject every mainland/non-floating trial and move surviving starts wholly into native island stone. */
    public static void prepareTrials(ChunkAccess chunk, long seed, Registry<Structure> registry) {
        for (var entry : new HashMap<>(chunk.getAllStarts()).entrySet()) {
            var key = registry.getResourceKey(entry.getKey()).orElseThrow();
            var candidate = entry.getValue();
            var candidateOrigin = candidate.getChunkPos();
            if (candidate.isValid() && SpokelandsTerrain.contains(candidateOrigin.getMiddleBlockX(), candidateOrigin.getMiddleBlockZ()) &&
                    key.identifier().getPath().startsWith("mineshaft")) {
                if (!spokeMineSelected(seed, candidateOrigin.x(), candidateOrigin.z())) {
                    chunk.setStartForStructure(entry.getKey(), StructureStart.INVALID_START);
                    continue;
                }
                var bounds = candidate.getBoundingBox();
                int dy = spokeMineShift(seed, candidateOrigin.getMiddleBlockX(), candidateOrigin.getMiddleBlockZ(),
                        bounds.minY(), bounds.maxY());
                for (var piece : candidate.getPieces()) piece.move(0, dy, 0);
                chunk.setStartForStructure(entry.getKey(), new StructureStart(
                        candidate.getStructure(), candidateOrigin, candidate.getReferences(),
                        new PiecesContainer(List.copyOf(candidate.getPieces()))));
                continue;
            }
            if (!key.identifier().getPath().equals("trial_chambers")) continue;
            var start = entry.getValue();
            if (!start.isValid()) continue;
            var origin = start.getChunkPos();
            if (!trialAllowed(origin.getMiddleBlockX(), origin.getMiddleBlockZ())) {
                chunk.setStartForStructure(entry.getKey(), StructureStart.INVALID_START);
                continue;
            }
            if (MistRegion.contains(origin.getMiddleBlockX(), origin.getMiddleBlockZ()) ||
                    FarlandsTerrain.stage(origin.getMiddleBlockX(), origin.getMiddleBlockZ()) == FarlandsTerrain.Stage.CORRUPTED) {
                continue;
            }
            int shift = Integer.MIN_VALUE;
            for (int bottom = 48; bottom <= 192; bottom += 8) {
                int dy = bottom - start.getBoundingBox().minY();
                boolean fits = true;
                for (var piece : start.getPieces()) {
                    var box = piece.getBoundingBox();
                    if (box.maxY() + dy + 4 >= 256) {
                        fits = false;
                        break;
                    }
                    for (int x = box.minX() - 4; x <= box.maxX() + 4 && fits; x += 4) {
                        for (int z = box.minZ() - 4; z <= box.maxZ() + 4 && fits; z += 4) {
                            for (int y = box.minY() + dy - 4; y <= box.maxY() + dy + 4; y += 4) {
                                var p = FarlandsWorld.project(x, z);
                                if (!trialAllowed(x, z) || !VanillaSkylands.solid(seed, p.depth() - FarlandsTerrain.start(FarlandsTerrain.Stage.FLOATING), y, p.tangent())) {
                                    fits = false;
                                    break;
                                }
                            }
                        }
                    }
                    if (fits) {
                        int lo = box.minY() + dy - 4, hi = box.maxY() + dy + 4;
                        for (int x = box.minX() - 4; x <= box.maxX() + 4 && fits; x++) {
                            for (int z = box.minZ() - 4; z <= box.maxZ() + 4 && fits; z++) {
                                if (!buried(seed, x, lo, z) || !buried(seed, x, hi, z)) fits = false;
                            }
                        }
                        for (int y = lo; y <= hi && fits; y++) {
                            for (int x = box.minX() - 4; x <= box.maxX() + 4 && fits; x++) {
                                if (!buried(seed, x, y, box.minZ() - 4) || !buried(seed, x, y, box.maxZ() + 4)) fits = false;
                            }
                            for (int z = box.minZ() - 4; z <= box.maxZ() + 4 && fits; z++) {
                                if (!buried(seed, box.minX() - 4, y, z) || !buried(seed, box.maxX() + 4, y, z)) fits = false;
                            }
                        }
                    }
                    if (!fits) break;
                }
                if (fits) {
                    shift = dy;
                    break;
                }
            }
            if (shift == Integer.MIN_VALUE) {
                chunk.setStartForStructure(entry.getKey(), StructureStart.INVALID_START);
                continue;
            }
            for (var piece : start.getPieces()) piece.move(0, shift, 0);
            chunk.setStartForStructure(entry.getKey(), new StructureStart(
                    start.getStructure(), origin, start.getReferences(),
                    new PiecesContainer(List.copyOf(start.getPieces()))));
        }
    }

    public static boolean buried(long seed, int x, int y, int z) {
        var p = FarlandsWorld.project(x, z);
        return FarlandsWorld.contains(x, z) && !SpokelandsTerrain.contains(x, z) &&
                FarlandsTerrain.stage(x, z) == FarlandsTerrain.Stage.FLOATING &&
                VanillaSkylands.solid(seed, p.depth() - FarlandsTerrain.start(FarlandsTerrain.Stage.FLOATING), y, p.tangent());
    }

    private static WorldGenLevel floatingMineWorld(WorldGenLevel world, StructureStart start) {
        var roofs = start.getPieces().stream().map(StructurePiece::getBoundingBox).toList();
        return (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class},
                (proxy, method, args) -> {
                    if (args != null && args.length == 3 && args[0] instanceof Heightmap.Types && method.getReturnType() == int.class) {
                        return world.getMaxY() + 1;
                    }
                    try {
                        Object result = method.invoke(world, args);
                        if (result instanceof BlockState state && state.isAir() &&
                                args != null && args.length == 1 && args[0] instanceof BlockPos pos) {
                            for (var roof : roofs) {
                                if (pos.getY() == roof.maxY() + 1 &&
                                        pos.getX() >= roof.minX() && pos.getX() <= roof.maxX() &&
                                        pos.getZ() >= roof.minZ() && pos.getZ() <= roof.maxZ()) {
                                    return Blocks.STONE.defaultBlockState();
                                }
                            }
                        }
                        return result;
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    public static void generate(ChunkGenerator generator, WorldGenLevel world, ChunkAccess chunk, StructureManager structures) {
        if (!structures.shouldGenerateStructures()) return;
        var registry = world.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var all = registry.stream()
                .sorted(Comparator.comparing(structure -> registry.getResourceKey(structure).orElseThrow().identifier().toString()))
                .toList();
        var pos = chunk.getPos();
        var random = new WorldgenRandom(new XoroshiroRandomSource(0L));
        long population = random.setDecorationSeed(world.getSeed(), pos.getMinBlockX(), pos.getMinBlockZ());
        var box = new BoundingBox(pos.getMinBlockX(), chunk.getMinY() + 1, pos.getMinBlockZ(),
                pos.getMaxBlockX(), chunk.getMaxY(), pos.getMaxBlockZ());
        boolean previous = PLACING.get();
        PLACING.set(true);
        try {
            for (var step : GenerationStep.Decoration.values()) {
                int index = 0;
                for (var structure : all) {
                    if (structure.step() != step) continue;
                    int decorator = index++;
                    var key = registry.getResourceKey(structure).orElseThrow();
                    random.setFeatureSeed(population, decorator, step.ordinal());
                    world.setCurrentlyGenerating(() -> String.valueOf(key.identifier()));
                    for (StructureStart start : structures.startsForStructure(pos.x(), pos.z(), structure)) {
                        var origin = start.getChunkPos();
                        if (accepts(key, origin.getMiddleBlockX(), origin.getMiddleBlockZ())) {
                            boolean mine = SpokelandsTerrain.contains(origin.getMiddleBlockX(), origin.getMiddleBlockZ()) &&
                                    key.identifier().getPath().startsWith("mineshaft");
                            start.placeInChunk(mine ? floatingMineWorld(world, start) : world, structures, generator, random, box, pos);
                        }
                    }
                }
            }
        } finally {
            world.setCurrentlyGenerating(null);
            PLACING.set(previous);
        }
    }
}
