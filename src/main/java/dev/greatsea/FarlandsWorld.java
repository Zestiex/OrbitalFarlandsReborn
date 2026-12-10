package dev.greatsea;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;

public final class FarlandsWorld {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("unstableterrain", "farlands");

    private FarlandsWorld() {}

    public static boolean supported(ChunkGenerator generator) {
        return UnstableWorldGen.isUnstable(generator);
    }

    public static boolean supported(ServerLevel world) {
        return enabledOverworld(world);
    }

    public static boolean enabledOverworld(ServerLevel world) {
        return GreatSea.FARLANDS.enabled && world.dimension().equals(Level.OVERWORLD) &&
                UnstableWorldGen.isUnstable(world.getChunkSource().getGenerator());
    }

    public static boolean contains(double x, double z) {
        return GreatSea.FARLANDS.enabled && Math.max(Math.abs(x), Math.abs(z)) >= GreatSea.FARLANDS.entryBoundary;
    }

    public static double depth(double x, double z) {
        return Math.max(0, Math.max(Math.abs(x), Math.abs(z)) - GreatSea.FARLANDS.entryBoundary);
    }

    public static boolean activePlayer(Player player) {
        if (!(player.level() instanceof ServerLevel world)) return false;
        if (!world.dimension().equals(Level.OVERWORLD) || !contains(player.getX(), player.getZ())) return false;
        return supported(world);
    }

    public record Point(int depth, int tangent) {}

    private static final class Projection {
        int x, z, boundary;
        Point point;
    }

    private static final ThreadLocal<Projection> PROJECTION = ThreadLocal.withInitial(Projection::new);

    public static Point project(int x, int z) {
        var cached = PROJECTION.get();
        int boundary = GreatSea.FARLANDS.entryBoundary;
        if (cached.point == null || cached.x != x || cached.z != z || cached.boundary != boundary) {
            cached.x = x;
            cached.z = z;
            cached.boundary = boundary;
            cached.point = Math.abs((long) x) >= Math.abs((long) z)
                    ? new Point((int) depth(x, z), z)
                    : new Point((int) depth(x, z), x);
        }
        return cached.point;
    }
}
