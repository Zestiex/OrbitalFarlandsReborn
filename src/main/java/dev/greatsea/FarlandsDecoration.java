package dev.greatsea;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.data.worldgen.features.VegetationFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Native trees and plant patches placed on the completed Farlands terrain. */
public final class FarlandsDecoration {
    public record TreeCandidate(int x, int z, long hash) {}

    private static final ThreadLocal<Integer> GENERATION_DEPTH = ThreadLocal.withInitial(() -> 0);

    private FarlandsDecoration() {}

    public static boolean isGenerating() {
        return GENERATION_DEPTH.get() > 0;
    }

    static int treeSpacing(FarlandsTerrain.Stage stage) {
        return switch (stage) {
            case CHERRY -> 7;
            case SPLIT, CHUNKS, DECAY -> 8;
            case GRAVEL, GRAVEL_AFTER_SPIKES, SPIKES -> 16;
            default -> 10;
        };
    }

    static double treeChance(FarlandsTerrain.Stage stage) {
        return switch (stage) {
            case CHERRY -> .30;
            case SPLIT -> .85;
            case REPEATING -> 0;
            case DECAY -> .4;
            case CHUNKS -> .65;
            case FLOATING -> .45;
            case CORRUPTED -> 0;
            case GRAVEL, GRAVEL_AFTER_SPIKES -> .20;
            case PLAINS, ORBITALS, PLAINS_HILLS -> 0;
            case SPIKES -> 0;
            case SAND_DUNES, SAND_FARLANDS, WATER, SKYGRID -> 0;
        };
    }

    static TreeCandidate treeCandidate(long seed, int gx, int gz, int spacing) {
        long hash = SeaTerrain.hash(seed + 9101, gx, gz);
        int x = gx * spacing + (int) (SeaTerrain.unit(SeaTerrain.hash(hash, 1, 0)) * spacing);
        int z = gz * spacing + (int) (SeaTerrain.unit(SeaTerrain.hash(hash, 0, 1)) * spacing);
        return new TreeCandidate(x, z, hash);
    }

    static TreeCandidate randomCandidate(long seed, int chunkX, int chunkZ, int index) {
        long hash = SeaTerrain.hash(seed + 9107 + index * 0x632BE59BD9B4E019L, chunkX, chunkZ);
        return new TreeCandidate(chunkX * 16 + (int) (SeaTerrain.unit(SeaTerrain.hash(hash, 3, 0)) * 16),
                chunkZ * 16 + (int) (SeaTerrain.unit(SeaTerrain.hash(hash, 0, 3)) * 16), hash);
    }

    private static boolean selected(TreeCandidate c) {
        if (!FarlandsWorld.contains(c.x(), c.z())) return false;
        var stage = FarlandsTerrain.stage(c.x(), c.z());
        if (stage == FarlandsTerrain.Stage.PLAINS_HILLS || stage == FarlandsTerrain.Stage.SAND_DUNES) {
            for (int dx : new int[]{-12, 12}) {
                for (int dz : new int[]{-12, 12}) {
                    if (!FarlandsWorld.contains(c.x() + dx, c.z() + dz) ||
                            SpokelandsTerrain.contains(c.x() + dx, c.z() + dz) ||
                            FarlandsTerrain.stage(c.x() + dx, c.z() + dz) != stage) {
                        return false;
                    }
                }
            }
        }
        int spacing = treeSpacing(stage);
        return SeaTerrain.unit(c.hash()) < treeChance(stage) * 256 / (spacing * spacing * 16.0);
    }

    static boolean separatedCandidate(long seed, TreeCandidate candidate) {
        int cx = Math.floorDiv(candidate.x(), 16), cz = Math.floorDiv(candidate.z(), 16);
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int i = 0; i < 16; i++) {
                    var other = randomCandidate(seed, cx + dx, cz + dz, i);
                    int distanceX = other.x() - candidate.x(), distanceZ = other.z() - candidate.z();
                    if (distanceX * distanceX + distanceZ * distanceZ >= 9 || other.equals(candidate) || !selected(other)) continue;
                    if (Long.compareUnsigned(other.hash(), candidate.hash()) < 0) return false;
                }
            }
        }
        return true;
    }

    public static boolean blocksFeatureWrite(long seed, int x, int z, boolean decorating, boolean placingStructure) {
        if (!FarlandsWorld.contains(x, z) || placingStructure) return false;
        if (!decorating) return true;
        if (SpokelandsTerrain.contains(x, z)) return false;
        var stage = FarlandsTerrain.stage(x, z);
        return FarlandsTerrain.missingChunk(seed, x, z) || stage == FarlandsTerrain.Stage.ORBITALS ||
                stage == FarlandsTerrain.Stage.CORRUPTED || FarlandsTerrain.bareSplit(x, z);
    }

    public static void decorate(ChunkAccess chunk, WorldGenLevel world) {
        int previous = GENERATION_DEPTH.get();
        GENERATION_DEPTH.set(previous + 1);
        try {
            decorateTerrain(chunk, world);
        } finally {
            if (previous == 0) GENERATION_DEPTH.remove();
            else GENERATION_DEPTH.set(previous);
        }
    }

    private static void decorateTerrain(ChunkAccess chunk, WorldGenLevel world) {
        long seed = world.getSeed();
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        if (SpokelandsTerrain.contains(sx + 8, sz + 8)) {
            SpokelandsDecoration.decorate(chunk, world);
            return;
        }
        if (FarlandsTerrain.stage(sx + 8, sz + 8) == FarlandsTerrain.Stage.FLOATING) floatingSprings(chunk, world);
        for (int i = 0; i < 16; i++) {
            var candidate = randomCandidate(seed, chunk.getPos().x(), chunk.getPos().z(), i);
            int x = candidate.x(), z = candidate.z();
            var stage = FarlandsTerrain.stage(x, z);
            if (FarlandsTemple.footprint(x, z) || FarlandsTerrain.bareSplit(x, z) ||
                    !selected(candidate) || !separatedCandidate(seed, candidate)) {
                continue;
            }
            var column = FarlandsTerrain.column(seed, x, z);
            if (FarlandsTemple.footprint(x, z) || column.voidColumn() || column.top() + 24 >= world.getMaxY()) continue;
            int ground = stage == FarlandsTerrain.Stage.FLOATING ? floatingSurface(world, x, z, candidate.hash(), 24) : column.top();
            if (ground < world.getMinY()) continue;
            BlockPos root = new BlockPos(x, ground + 1, z);
            if (!stableTreeRoot(world, seed, root)) continue;
            Holder<Biome> biome = world.getBiome(root);
            var feature = treeFeature(stage, biome, candidate.hash());
            if (feature != null) generate(world, feature, candidate.hash(), root);
        }
        for (int i = 0; i < 12; i++) {
            long hash = SeaTerrain.hash(seed + 9131, sx + i * 31L, sz - i * 17L);
            int x = sx + (int) (SeaTerrain.unit(SeaTerrain.hash(hash, 3, 1)) * 16);
            int z = sz + (int) (SeaTerrain.unit(SeaTerrain.hash(hash, 1, 3)) * 16);
            var stage = FarlandsTerrain.stage(x, z);
            if (FarlandsTerrain.bareSplit(x, z) || stage == FarlandsTerrain.Stage.CORRUPTED ||
                    stage == FarlandsTerrain.Stage.PLAINS || stage == FarlandsTerrain.Stage.ORBITALS ||
                    stage == FarlandsTerrain.Stage.GRAVEL || stage == FarlandsTerrain.Stage.GRAVEL_AFTER_SPIKES ||
                    stage == null || (FarlandsTerrain.nativeStage(stage) && stage != FarlandsTerrain.Stage.CHERRY) ||
                    stage == FarlandsTerrain.Stage.WATER || stage == FarlandsTerrain.Stage.SKYGRID ||
                    stage == FarlandsTerrain.Stage.SAND_FARLANDS) {
                continue;
            }
            if (stage == FarlandsTerrain.Stage.CHERRY && i >= 2) continue;
            if (stage == FarlandsTerrain.Stage.SAND_DUNES) continue;
            var column = FarlandsTerrain.column(seed, x, z);
            if (FarlandsTemple.footprint(x, z) || column.voidColumn() || column.top() + 4 >= world.getMaxY()) continue;
            int ground = stage == FarlandsTerrain.Stage.FLOATING ? floatingSurface(world, x, z, hash, 4) : column.top();
            if (ground < world.getMinY()) continue;
            BlockPos root = new BlockPos(x, ground + 1, z);
            BlockState soil = world.getBlockState(root.below());
            if (!world.getBlockState(root).isAir()) continue;
            if (soil.is(Blocks.SAND)) {
                if (stage == FarlandsTerrain.Stage.SAND_FARLANDS || stage == FarlandsTerrain.Stage.FLOATING ||
                        stage == FarlandsTerrain.Stage.CHUNKS || stage == FarlandsTerrain.Stage.SPLIT) {
                    generate(world, i % 4 == 0 ? VegetationFeatures.CACTUS : VegetationFeatures.DEAD_BUSH, hash, root);
                }
            } else if (treeSoil(soil) && !FarlandsTerrain.bareSplit(x, z)) {
                var biome = world.getBiome(root);
                ResourceKey<Feature> feature;
                if (stage == FarlandsTerrain.Stage.CHERRY || biome.is(Biomes.CHERRY_GROVE)) {
                    feature = VegetationFeatures.FLOWER_CHERRY;
                } else if (taiga(biome)) {
                    feature = i % 4 == 0 ? VegetationFeatures.BERRY_BUSH : VegetationFeatures.TAIGA_GRASS;
                } else if (biome.is(Biomes.JUNGLE) || biome.is(Biomes.BAMBOO_JUNGLE) || biome.is(Biomes.SPARSE_JUNGLE)) {
                    feature = i % 5 == 0 ? VegetationFeatures.MELON : i % 4 == 0 ? VegetationFeatures.BAMBOO_NO_PODZOL : VegetationFeatures.GRASS_JUNGLE;
                } else if (biome.is(Biomes.FLOWER_FOREST)) {
                    feature = i % 3 == 0 ? VegetationFeatures.FLOWER_FLOWER_FOREST : VegetationFeatures.GRASS;
                } else if (biome.is(Biomes.MEADOW)) {
                    feature = i % 3 == 0 ? VegetationFeatures.FLOWER_MEADOW : VegetationFeatures.WILDFLOWER;
                } else if (biome.is(Biomes.MUSHROOM_FIELDS)) {
                    feature = i % 2 == 0 ? VegetationFeatures.BROWN_MUSHROOM : VegetationFeatures.RED_MUSHROOM;
                } else {
                    feature = i % 4 == 0 ? VegetationFeatures.FLOWER_PLAIN : VegetationFeatures.GRASS;
                }
                generate(world, feature, hash, root);
            }
        }
        decorateDunes(world, chunk.getPos().x(), chunk.getPos().z());
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = sx + dx, z = sz + dz;
                var stage = FarlandsTerrain.stage(x, z);
                if (FarlandsTemple.footprint(x, z) || FarlandsTerrain.bareSplit(x, z) ||
                        stage == null || FarlandsTerrain.nativeStage(stage) || stage == FarlandsTerrain.Stage.SPIKES) {
                    continue;
                }
                if (stage == FarlandsTerrain.Stage.FLOATING && FarlandsBiomes.skin(seed, x, z) == 7) {
                    for (int y = world.getMinY(); y < Math.min(220, world.getMaxY()); y++) {
                        BlockPos pos = new BlockPos(x, y + 1, z);
                        BlockState snow = Blocks.SNOW.defaultBlockState();
                        if (treeSoil(world.getBlockState(pos.below())) && world.getBlockState(pos).isAir() && snow.canSurvive(world, pos)) {
                            world.setBlock(pos, snow, 2);
                        }
                    }
                    continue;
                }
                var column = FarlandsTerrain.column(seed, x, z);
                if (column.voidColumn() || column.material() != 7 || column.top() + 1 >= world.getMaxY()) continue;
                BlockPos pos = new BlockPos(x, column.top() + 1, z);
                BlockState snow = Blocks.SNOW.defaultBlockState();
                if (world.getBlockState(pos).isAir() && snow.canSurvive(world, pos)) world.setBlock(pos, snow, 2);
            }
        }
    }

    static boolean dunePlantSelected(long seed, int chunkX, int chunkZ, int slot) {
        long hash = SeaTerrain.hash(seed + 9141 + slot * 0x632BE59BD9B4E019L, chunkX, chunkZ);
        return SeaTerrain.unit(hash) < (slot == 0 ? .25 : slot == 1 ? .65 : .25);
    }

    record DunePlantCandidate(int x, int z, long hash) {}

    static DunePlantCandidate dunePlantCandidate(long seed, int chunkX, int chunkZ, int slot, int attempt) {
        long hash = SeaTerrain.hash(seed + 9143 + slot * 37, chunkX, chunkZ);
        int cell = (int) Math.floorMod((hash & 0x7fffffffL) + attempt * 53L, 196);
        return new DunePlantCandidate(chunkX * 16 + 1 + cell % 14, chunkZ * 16 + 1 + cell / 14, SeaTerrain.hash(hash, attempt, 17));
    }

    private static void decorateDunes(WorldGenLevel world, int chunkX, int chunkZ) {
        long seed = world.getSeed();
        for (int slot = 0; slot < 3; slot++) {
            if (!dunePlantSelected(seed, chunkX, chunkZ, slot)) continue;
            var state = (slot == 0 ? Blocks.CACTUS : Blocks.DEAD_BUSH).defaultBlockState();
            for (int attempt = 0; attempt < (slot == 0 ? 196 : 12); attempt++) {
                var candidate = dunePlantCandidate(seed, chunkX, chunkZ, slot, attempt);
                long hash = candidate.hash();
                int x = candidate.x(), z = candidate.z();
                if (FarlandsTerrain.stage(x, z) != FarlandsTerrain.Stage.SAND_DUNES) continue;
                int top = FarlandsTerrain.column(seed, x, z).top();
                var root = new BlockPos(x, top + 1, z);
                if (root.getY() > world.getMaxY() || !world.getBlockState(root.below()).is(Blocks.SAND) ||
                        !world.getBlockState(root).isAir() || !state.canSurvive(world, root)) {
                    continue;
                }
                world.setBlock(root, state, 2);
                if (slot == 0) {
                    int height = 1 + (int) (SeaTerrain.unit(SeaTerrain.hash(hash, 3, 4)) * 3);
                    for (int dy = 1; dy < height && top + 1 + dy <= world.getMaxY(); dy++) {
                        var at = root.above(dy);
                        if (!world.getBlockState(at).isAir() || !state.canSurvive(world, at)) break;
                        world.setBlock(at, state, 2);
                    }
                }
                break;
            }
        }
    }

    private static boolean treeSoil(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) ||
                state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM);
    }

    private static boolean stableTreeRoot(WorldGenLevel world, long seed, BlockPos root) {
        if (!treeSoil(world.getBlockState(root.below()))) return false;
        BlockState above = world.getBlockState(root);
        if (!above.isAir() && !above.is(Blocks.SNOW) && !above.is(Blocks.SHORT_GRASS) &&
                !above.is(Blocks.FERN) && !above.is(Blocks.PINK_PETALS)) {
            return false;
        }
        int ground = root.getY() - 1;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (FarlandsTerrain.stage(root.getX(), root.getZ()) == FarlandsTerrain.Stage.FLOATING) {
                    boolean support = false;
                    for (int dy = -3; dy <= 3; dy++) {
                        var pos = new BlockPos(root.getX() + dx, ground + dy, root.getZ() + dz);
                        if (treeSoil(world.getBlockState(pos)) && world.getBlockState(pos.above()).isAir()) {
                            support = true;
                            break;
                        }
                    }
                    if (!support) return false;
                } else {
                    var neighbour = FarlandsTerrain.column(seed, root.getX() + dx, root.getZ() + dz);
                    if (neighbour.voidColumn() || Math.abs(neighbour.top() - ground) > 3) return false;
                }
            }
        }
        return true;
    }

    private static int floatingSurface(WorldGenLevel world, int x, int z, long hash, int headroom) {
        int count = 0, chosen = world.getMinY() - 1;
        for (int y = world.getMinY(); y < Math.min(220, world.getMaxY() - headroom); y++) {
            var soil = new BlockPos(x, y, z);
            var above = world.getBlockState(soil.above());
            if (!treeSoil(world.getBlockState(soil)) || (!above.isAir() && !above.is(Blocks.SNOW) && !above.is(Blocks.SHORT_GRASS))) {
                continue;
            }
            if (SeaTerrain.unit(SeaTerrain.hash(hash, y, 9)) * ++count < 1) chosen = y;
        }
        return chosen;
    }

    private static void floatingSprings(ChunkAccess chunk, WorldGenLevel world) {
        long hash = SeaTerrain.hash(world.getSeed() + 9157, chunk.getPos().x(), chunk.getPos().z());
        double chance = SeaTerrain.unit(hash);
        if (chance >= .15) return;
        boolean lava = chance < .03;
        var registry = world.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var trial = registry.getValueOrThrow(BuiltinStructures.TRIAL_CHAMBERS);
        var chambers = new ArrayList<StructureStart>();
        var own = chunk.getStartForStructure(trial);
        if (own != null && own.isValid()) chambers.add(own);
        var references = chunk.getReferencesForStructure(trial);
        if (references != null) {
            for (long reference : references) {
                var origin = ChunkPos.unpack(reference);
                var start = world.getChunk(origin.x(), origin.z()).getStartForStructure(trial);
                if (start != null && start.isValid()) chambers.add(start);
            }
        }
        for (int i = 0; i < 8; i++) {
            long h = SeaTerrain.hash(hash, i, 17);
            var root = new BlockPos(
                    chunk.getPos().getMinBlockX() + 1 + (int) (SeaTerrain.unit(SeaTerrain.hash(h, 1, 2)) * 14),
                    12 + (int) (SeaTerrain.unit(SeaTerrain.hash(h, 3, 4)) * 224),
                    chunk.getPos().getMinBlockZ() + 1 + (int) (SeaTerrain.unit(SeaTerrain.hash(h, 5, 6)) * 14));
            if (!world.getBlockState(root).is(Blocks.STONE)) continue;
            boolean protectedChamber = false;
            for (var chamber : chambers) {
                if (chamber.getBoundingBox().inflatedBy(8).isInside(root)) {
                    protectedChamber = true;
                    break;
                }
            }
            if (protectedChamber) continue;
            if (generate(world, lava ? MiscOverworldFeatures.SPRING_LAVA_OVERWORLD : MiscOverworldFeatures.SPRING_WATER, h, root)) {
                break;
            }
        }
    }

    private static boolean taiga(Holder<Biome> biome) {
        return biome.is(Biomes.TAIGA) || biome.is(Biomes.SNOWY_TAIGA) ||
                biome.is(Biomes.OLD_GROWTH_PINE_TAIGA) || biome.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA);
    }

    private static ResourceKey<Feature> treeFeature(FarlandsTerrain.Stage stage, Holder<Biome> biome, long hash) {
        if (stage == FarlandsTerrain.Stage.CHERRY || biome.is(Biomes.CHERRY_GROVE)) return TreeFeatures.CHERRY;
        if (biome.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA)) return VegetationFeatures.TREES_OLD_GROWTH_SPRUCE_TAIGA;
        if (biome.is(Biomes.OLD_GROWTH_PINE_TAIGA)) return VegetationFeatures.TREES_OLD_GROWTH_PINE_TAIGA;
        if (taiga(biome) || biome.is(Biomes.SNOWY_PLAINS)) return TreeFeatures.SPRUCE;
        if (biome.is(Biomes.DESERT) || biome.is(Biomes.BADLANDS) ||
                biome.is(Biomes.ERODED_BADLANDS) || biome.is(Biomes.ICE_SPIKES)) return null;
        if (biome.is(Biomes.BIRCH_FOREST) || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)) return TreeFeatures.BIRCH;
        if (biome.is(Biomes.FLOWER_FOREST)) return VegetationFeatures.TREES_FLOWER_FOREST;
        if (biome.is(Biomes.MEADOW)) return VegetationFeatures.MEADOW_TREES;
        if (biome.is(Biomes.SAVANNA) || biome.is(Biomes.SAVANNA_PLATEAU) || biome.is(Biomes.WINDSWEPT_SAVANNA)) return TreeFeatures.ACACIA;
        if (biome.is(Biomes.JUNGLE) || biome.is(Biomes.BAMBOO_JUNGLE)) return VegetationFeatures.TREES_JUNGLE;
        if (biome.is(Biomes.SPARSE_JUNGLE)) return VegetationFeatures.TREES_SPARSE_JUNGLE;
        if (biome.is(Biomes.DARK_FOREST)) return TreeFeatures.DARK_OAK;
        if (biome.is(Biomes.MUSHROOM_FIELDS)) return (hash & 1) == 0 ? TreeFeatures.HUGE_RED_MUSHROOM : TreeFeatures.HUGE_BROWN_MUSHROOM;
        return biome.is(Biomes.FOREST) ? VegetationFeatures.TREES_BIRCH_AND_OAK_LEAF_LITTER : TreeFeatures.OAK;
    }

    static void repeatSplitDecoration(WorldGenLevel world, Map<BlockPos, BlockState> writes) {
        for (var entry : writes.entrySet()) {
            var source = entry.getKey();
            var state = entry.getValue();
            if (source.getY() < 145 || SpokelandsTerrain.contains(source.getX(), source.getZ()) ||
                    FarlandsTerrain.stage(source.getX(), source.getZ()) != FarlandsTerrain.Stage.SPLIT) {
                continue;
            }
            boolean tree = state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES);
            for (int y = source.getY() - 51; y >= world.getMinY(); y -= 51) {
                var at = new BlockPos(source.getX(), y, source.getZ());
                if (FarlandsTemple.contains(at.getX(), y, at.getZ())) continue;
                if (tree) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dz == 0) continue;
                            var air = at.offset(dx, 0, dz);
                            var old = world.getBlockState(air);
                            if (old.is(Blocks.STONE) || old.is(Blocks.DEEPSLATE)) world.setBlock(air, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
                world.setBlock(at, state, 2);
            }
        }
    }

    private static boolean generate(WorldGenLevel world, ResourceKey<Feature> key, long hash, BlockPos root) {
        Feature feature = world.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(key).value();
        var generator = world.getLevel().getChunkSource().getGenerator();
        if (SpokelandsTerrain.contains(root.getX(), root.getZ()) ||
                FarlandsTerrain.stage(root.getX(), root.getZ()) != FarlandsTerrain.Stage.SPLIT) {
            return feature.place(world, generator, RandomSource.create(hash), root);
        }
        var writes = new LinkedHashMap<BlockPos, BlockState>();
        var captured = (WorldGenLevel) Proxy.newProxyInstance(FarlandsDecoration.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> {
                    boolean write = method.getName().equals("setBlock") && args != null && args.length >= 3 &&
                            args[0] instanceof BlockPos && args[1] instanceof BlockState;
                    if (write) {
                        var pos = (BlockPos) args[0];
                        var state = (BlockState) args[1];
                        if (FarlandsTemple.footprint(pos.getX(), pos.getZ())) return false;
                        if (state.hasProperty(BlockStateProperties.PERSISTENT)) {
                            state = state.setValue(BlockStateProperties.PERSISTENT, true);
                            args = args.clone();
                            args[1] = state;
                        }
                    }
                    Object result;
                    try {
                        result = method.invoke(world, args);
                    } catch (java.lang.reflect.InvocationTargetException ex) {
                        throw ex.getCause();
                    }
                    if (write && Boolean.TRUE.equals(result)) {
                        writes.put(((BlockPos) args[0]).immutable(), (BlockState) args[1]);
                    }
                    return result;
                });
        boolean result = feature.place(captured, generator, RandomSource.create(hash), root);
        repeatSplitDecoration(world, writes);
        return result;
    }
}
