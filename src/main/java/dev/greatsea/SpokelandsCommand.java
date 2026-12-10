package dev.greatsea;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Named navigation to the separate negative-coordinate terrain sequence. */
public final class SpokelandsCommand {
    private static final String[] NAMES = {
        "plains", "flower_hills", "red_plains", "winding", "dark_forest", "bridges", "rainbow_forest", "sand_lands", "sculk_forest"
    };
    private static final String[] LABELS = {
        "Spokelands Plains", "Flower Hills", "Red Plains", "Winding Lands", "Dark Forest",
        "Bridges", "Rainbow Forest", "Sand Lands", "Sculk Forest"
    };

    private SpokelandsCommand() {}

    public static String name(SpokelandsTerrain.Region region) {
        return NAMES[region.ordinal()];
    }

    public static String label(SpokelandsTerrain.Region region) {
        return LABELS[region.ordinal()];
    }

    private static CommandSyntaxException error(String text) {
        return new SimpleCommandExceptionType(Component.literal(text)).create();
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("spokelands")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(c -> teleport(c.getSource(), SpokelandsTerrain.Region.CLASSIC, false));
        root.then(Commands.literal("list").executes(c -> list(c.getSource())));
        for (var region : SpokelandsTerrain.Region.values()) {
            var named = Commands.literal(name(region)).executes(c -> teleport(c.getSource(), region, false));
            named.then(Commands.literal("north").executes(c -> teleport(c.getSource(), region, false)));
            named.then(Commands.literal("west").executes(c -> teleport(c.getSource(), region, true)));
            root.then(named);
        }
        dispatcher.register(root);
    }

    private static int list(CommandSourceStack source) {
        var text = new StringBuilder("/spokelands <name> [north|west] — north is the default:");
        for (var region : SpokelandsTerrain.Region.values()) text.append('\n').append(name(region));
        source.sendSuccess(() -> Component.literal(text.toString()), false);
        return 1;
    }

    private static int teleport(CommandSourceStack source, SpokelandsTerrain.Region region, boolean west)
            throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var world = source.getServer().overworld();
        if (!FarlandsWorld.enabledOverworld(world))
            throw error("Spokelands teleport requires an Unstable world with Farlands enabled.");
        var feet = destination(world, region, west);
        if (!player.teleportTo(
                world, feet.getX() + .5, feet.getY(), feet.getZ() + .5, Set.of(), player.getYRot(), player.getXRot(), true))
            throw error("Could not teleport to " + label(region) + ".");
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.stopFallFlying();
        player.closeContainer();
        source.sendSuccess(
                () -> Component.literal("Teleported to " + label(region) + " on the " + (west ? "west" : "north") + " face."),
                false);
        return 1;
    }

    /** Finds real safe footing at the region entrance; creates no teleport platforms. */
    public static BlockPos destination(ServerLevel world, SpokelandsTerrain.Region region, boolean west)
            throws CommandSyntaxException {
        long entrance = (long) GreatSea.FARLANDS.entryBoundary + SpokelandsTerrain.start(region);
        if (entrance > 29_999_872L)
            throw error("This Spokelands region is beyond Minecraft's coordinate limit.");
        int outward = ((int) entrance + 3) & ~3;
        for (int radius = 0; radius <= 128; radius += 4) {
            for (int tangent = -radius; tangent <= radius; tangent += 4)
                for (int advance = -radius; advance <= radius; advance += 4) {
                    if (radius > 0 && Math.abs(tangent) != radius && Math.abs(advance) != radius) continue;
                    int x = west ? -(outward + advance) : tangent, z = west ? tangent : -(outward + advance);
                    if (!SpokelandsTerrain.contains(x, z)
                            || SpokelandsTerrain.region(x, z) != region
                            || !world.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z))) continue;
                    world.getChunk(x >> 4, z >> 4);
                    int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    if (y <= world.getMinY() || y >= world.getMaxY()) continue;
                    var feet = new BlockPos(x, y, z);
                    if (!world.getBlockState(feet).isAir() || !world.getBlockState(feet.above()).isAir()) continue;
                    var below = feet.below();
                    var floor = world.getBlockState(below);
                    if (floor.isFaceSturdy(world, below, Direction.UP) && !floor.is(Blocks.MAGMA_BLOCK)) return feet;
                }
        }
        throw error("No clear landing found at the start of " + label(region) + "; teleport cancelled.");
    }
}
