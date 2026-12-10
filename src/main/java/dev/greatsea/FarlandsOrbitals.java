package dev.greatsea;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;

/** Full-size orbital machine suspended in a seed-selected transverse void corridor. */
final class FarlandsOrbitals {
    static final FarlandsChunkTemplate SAMPLE = FarlandsChunkTemplate.load("orbitals");
    static final int BASE_Y = 118;
    static final int TANGENT = -5000;
    static final int SILOS = 100;
    static final int SPACING = 100;
    private static final int FIRST_SECTION = 80, FIRST_PLATE = 131;
    private static final int LAST_SECTION = FIRST_SECTION + (SILOS - 1) * SPACING;
    static final int DEPTH = LAST_SECTION + 57;

    static int center() {
        return FarlandsTerrain.start(FarlandsTerrain.Stage.ORBITALS) +
                GreatSea.FARLANDS.stageWidths[FarlandsTerrain.Stage.ORBITALS.ordinal()] / 2;
    }

    static int length(long seed) {
        return 160;
    }

    static int origin(long seed) {
        return center() - SAMPLE.width / 2;
    }

    static boolean gap(long seed, int x, int z) {
        if (SpokelandsTerrain.contains(x, z) || !FarlandsWorld.contains(x, z) ||
                FarlandsTerrain.stage(x, z) != FarlandsTerrain.Stage.ORBITALS) {
            return false;
        }
        int a = FarlandsWorld.project(x, z).depth();
        return a >= center() - length(seed) / 2 && a < center() - length(seed) / 2 + length(seed);
    }

    static int a(long seed, int x, int z) {
        return FarlandsWorld.project(x, z).depth() - origin(seed);
    }

    static int tangentOrigin() {
        return TANGENT - SAMPLE.depth / 2;
    }

    static int b(int x, int z) {
        return FarlandsWorld.project(x, z).tangent() - tangentOrigin();
    }

    static BlockPos position(long seed, int a, int y, int b) {
        return new BlockPos(GreatSea.FARLANDS.entryBoundary + origin(seed) + a, y, tangentOrigin() + b);
    }

    static BlockPos plate(long seed, int silo) {
        return position(seed, 106, BASE_Y + 81, FIRST_PLATE + silo * SPACING);
    }

    static int sourceColumn(int b) {
        if (b < 970) return b;
        if (b >= LAST_SECTION) return 1690 + b - LAST_SECTION;
        return FIRST_SECTION + SPACING + Math.floorMod(b - FIRST_SECTION, SPACING);
    }

    static int section(int b) {
        return Math.floorDiv(b - FIRST_SECTION, SPACING);
    }

    static int nearestSilo(BlockPos pos) {
        return Math.max(0, Math.min(SILOS - 1, Math.floorDiv(pos.getZ() - tangentOrigin() - FIRST_PLATE + SPACING / 2, SPACING)));
    }

    static BlockPos controlLever(long seed) {
        return position(seed, 16, BASE_Y + 104, 19);
    }

    static BlockPos controlLanding(long seed) {
        return position(seed, 15, BASE_Y + 104, 19);
    }

    static boolean contains(long seed, int x, int y, int z) {
        int a = a(seed, x, z), b = b(x, z);
        return StructurePolicy.enabled() && face(x, z) == 0 && FarlandsWorld.contains(x, z) &&
                FarlandsTerrain.stage(x, z) == FarlandsTerrain.Stage.ORBITALS &&
                a >= 0 && a < SAMPLE.width && b >= 0 && b < DEPTH && y >= BASE_Y && y < BASE_Y + SAMPLE.height;
    }

    static boolean hasBlock(long seed, int x, int y, int z) {
        return contains(seed, x, y, z) && SAMPLE.material(a(seed, x, z), y - BASE_Y, sourceColumn(b(x, z))) != 0;
    }

    static int material(long seed, int x, int y, int z) {
        return hasBlock(seed, x, y, z) ? 42 : 0;
    }

    static BlockState orient(BlockState s, int face) {
        if (face == 0) return s;
        if (face == 1) return s.mirror(Mirror.FRONT_BACK);
        s = s.mirror(Mirror.LEFT_RIGHT).rotate(Rotation.CLOCKWISE_90);
        return face == 3 ? s.mirror(Mirror.LEFT_RIGHT) : s;
    }

    static int face(int x, int z) {
        return Math.abs((long) x) >= Math.abs((long) z) ? (x < 0 ? 1 : 0) : (z < 0 ? 3 : 2);
    }

    static BlockState state(long seed, int x, int y, int z) {
        return contains(seed, x, y, z)
                ? SAMPLE.state(a(seed, x, z), y - BASE_Y, sourceColumn(b(x, z)))
                : Blocks.AIR.defaultBlockState();
    }

    private static List<CompoundTag> load(String name) {
        InputStream stream = FarlandsOrbitals.class.getResourceAsStream("/assets/unstableterrain/farlands/orbitals-" + name + ".snbt.gz");
        if (stream != null) {
            try (var reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8))) {
                var result = new ArrayList<CompoundTag>();
                for (String line; (line = reader.readLine()) != null; ) {
                    result.add(TagParser.parseCompoundFully(line));
                }
                return List.copyOf(result);
            } catch (Exception e) {
                throw new IllegalStateException("Cannot load orbital " + name, e);
            }
        }
        return name.equals("entities") ? proceduralControlEntities() : List.of();
    }

    /** Procedural iron golem and minecart+breeze control pair seated beside the control lever. */
    private static List<CompoundTag> proceduralControlEntities() {
        List<CompoundTag> list = new ArrayList<>(2);

        CompoundTag golem = new CompoundTag();
        golem.putString("id", "minecraft:iron_golem");
        golem.put("Pos", entityPosition(19.5, 104.0, 18.5));
        golem.putBoolean("Invulnerable", true);
        golem.putBoolean("NoAI", false);
        golem.putBoolean("PersistenceRequired", true);
        list.add(golem);

        CompoundTag minecart = new CompoundTag();
        minecart.putString("id", "minecraft:minecart");
        minecart.put("Pos", entityPosition(21.5, 104.0, 19.5));
        CompoundTag breeze = new CompoundTag();
        breeze.putString("id", "minecraft:breeze");
        breeze.put("Pos", entityPosition(21.5, 104.1875, 19.5));
        breeze.putBoolean("Invulnerable", true);
        breeze.putBoolean("PersistenceRequired", true);
        ListTag passengers = new ListTag();
        passengers.add(breeze);
        minecart.put("Passengers", passengers);
        list.add(minecart);

        return List.copyOf(list);
    }

    private static final class Data {
        static final List<CompoundTag> TILES = load("tiles"), ENTITIES = load("entities");
        static final Map<Integer, List<CompoundTag>> BY_COLUMN = new HashMap<>();

        static {
            for (var n : TILES) {
                BY_COLUMN.computeIfAbsent(n.getIntOr("x", 0) + SAMPLE.width * n.getIntOr("z", 0), k -> new ArrayList<>()).add(n);
            }
        }
    }

    static List<CompoundTag> tiles() {
        return Data.TILES;
    }

    static List<CompoundTag> entities() {
        return Data.ENTITIES;
    }

    static void populate(ChunkAccess chunk, long seed) {
        if (!StructurePolicy.enabled()) return;
        int sx = chunk.getPos().getMinBlockX(), sz = chunk.getPos().getMinBlockZ();
        if (face(sx + 8, sz + 8) != 0) return;
        int startA = a(seed, sx, sz), endA = a(seed, sx + 15, sz + 15), startB = b(sx, sz), endB = b(sx + 15, sz + 15);
        if (Math.max(startA, endA) < 0 || Math.min(startA, endA) >= SAMPLE.width ||
                Math.max(startB, endB) < 0 || Math.min(startB, endB) >= DEPTH) {
            return;
        }
        for (int z = sz; z < sz + 16; z++) {
            for (int x = sx; x < sx + 16; x++) {
                int a = a(seed, x, z), b = b(x, z);
                if (a < 0 || a >= SAMPLE.width || b < 0 || b >= DEPTH) continue;
                for (var source : Data.BY_COLUMN.getOrDefault(a + SAMPLE.width * sourceColumn(b), List.of())) {
                    var n = source.copy();
                    n.putInt("x", x);
                    n.putInt("y", BASE_Y + source.getIntOr("y", 0));
                    n.putInt("z", z);
                    chunk.setBlockEntityNbt(n);
                }
            }
        }
        if (!(chunk instanceof ProtoChunk proto)) return;
        int face = face(sx, sz), base = GreatSea.FARLANDS.entryBoundary + origin(seed);
        for (var source : Data.ENTITIES) {
            var p = source.getListOrEmpty("Pos");
            if (p.size() != 3) continue;
            double a = p.getDoubleOr(0, 0), b = p.getDoubleOr(2, 0) + tangentOrigin();
            double outward = face == 1 || face == 3 ? 1 - base - a : base + a;
            double x = face < 2 ? outward : b, z = face < 2 ? b : outward;
            if (Math.floor(x) < sx || Math.floor(x) >= sx + 16 || Math.floor(z) < sz || Math.floor(z) >= sz + 16) continue;
            double y = BASE_Y + p.getDoubleOr(1, 0);
            var n = source.copy();
            n.remove("UUID");
            n.put("Pos", entityPosition(x, y, z));
            if (n.getStringOr("id", "").equals("minecraft:iron_golem")) markControlMob(n, OrbitalRuntime.GOLEM_TAG);
            for (var passenger : n.getListOrEmpty("Passengers")) {
                if (passenger instanceof CompoundTag mob && mob.getStringOr("id", "").equals("minecraft:breeze")) {
                    markControlMob(mob, OrbitalRuntime.BREEZE_TAG);
                    mob.put("Pos", entityPosition(x, y + .1875, z));
                }
            }
            var motion = source.getListOrEmpty("Motion");
            if (motion.size() == 3) {
                double mx = motion.getDoubleOr(0, 0), mz = motion.getDoubleOr(2, 0);
                if (face == 1 || face == 3) mx = -mx;
                var m = new ListTag();
                m.add(DoubleTag.valueOf(face < 2 ? mx : mz));
                m.add(DoubleTag.valueOf(motion.getDoubleOr(1, 0)));
                m.add(DoubleTag.valueOf(face < 2 ? mz : mx));
                n.put("Motion", m);
            }
            var rotation = source.getListOrEmpty("Rotation");
            if (rotation.size() == 2) {
                float yaw = rotation.getFloatOr(0, 0);
                yaw = switch (face) {
                    case 1 -> -yaw;
                    case 2 -> -90 - yaw;
                    case 3 -> 90 + yaw;
                    default -> yaw;
                };
                var r = new ListTag();
                r.add(FloatTag.valueOf(yaw));
                r.add(FloatTag.valueOf(rotation.getFloatOr(1, 0)));
                n.put("Rotation", r);
            }
            proto.addEntity(n);
        }
    }

    private static ListTag entityPosition(double x, double y, double z) {
        var position = new ListTag();
        position.add(DoubleTag.valueOf(x));
        position.add(DoubleTag.valueOf(y));
        position.add(DoubleTag.valueOf(z));
        return position;
    }

    private static void markControlMob(CompoundTag mob, String tag) {
        var tags = mob.getListOrEmpty("Tags");
        tags.add(StringTag.valueOf(tag));
        mob.put("Tags", tags);
        mob.putBoolean("PersistenceRequired", true);
    }
}
