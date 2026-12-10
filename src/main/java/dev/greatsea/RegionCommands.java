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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Named navigation to real generated terrain; never creates landing platforms. */
public final class RegionCommands {
    private RegionCommands() {}

    private static CommandSyntaxException error(String text) {
        return new SimpleCommandExceptionType(Component.literal(text)).create();
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var sea = Commands.literal("greatsea")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(c -> teleport(c.getSource(), "beach"));
        for (String name : new String[]{"beach", "ocean", "outer_beach"})
            sea.then(Commands.literal(name).executes(c -> teleport(c.getSource(), name)));
        sea.then(Commands.literal("list").executes(c -> {
            c.getSource().sendSuccess(() -> Component.literal("/greatsea beach | ocean | outer_beach"), false);
            return 1;
        }));
        dispatcher.register(sea);
        for (String name : new String[]{"amplified", "underworld", "mist"})
            dispatcher.register(Commands.literal(name)
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(c -> teleport(c.getSource(), name)));
    }

    public static ServerLevel world(CommandSourceStack source, String name) throws CommandSyntaxException {
        var world = name.equals("underworld")
                ? source.getServer().getLevel(Level.NETHER)
                : source.getServer().overworld();
        if (world == null
                || (name.equals("underworld")
                        ? !UnstableNether.supported(world)
                        : !UnstableWorldGen.isUnstable(world.getChunkSource().getGenerator())))
            throw error("This destination requires an Unstable world.");
        if (!name.equals("amplified")
                && !name.equals("underworld")
                && !name.equals("mist")
                && !GreatSea.CONFIG.enabled) throw error("Great Sea is disabled.");
        return world;
    }

    private static int teleport(CommandSourceStack source, String name) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var world = world(source, name);
        var feet = destination(world, name);
        if (!player.teleportTo(
                world, feet.getX() + .5, feet.getY(), feet.getZ() + .5, Set.of(), player.getYRot(), player.getXRot(), true))
            throw error("Could not teleport to " + name + ".");
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.stopFallFlying();
        player.closeContainer();
        source.sendSuccess(() -> Component.literal("Teleported to " + name + "."), false);
        return 1;
    }

    public static BlockPos destination(ServerLevel world, String name) throws CommandSyntaxException {
        int center = switch (name) {
            case "amplified" -> AmplifiedTerrain.START;
            case "mist" -> MistRegion.CENTER_X;
            case "underworld" -> 0;
            case "beach" -> GreatSea.CONFIG.innerBoundary + GreatSea.CONFIG.beachWidth / 2;
            case "ocean" -> GreatSea.CONFIG.innerBoundary
                    + GreatSea.CONFIG.beachWidth
                    + GreatSea.CONFIG.underwaterSlopeWidth
                    + 1024;
            case "outer_beach" -> GreatSea.CONFIG.outerBoundary - GreatSea.CONFIG.beachWidth / 2;
            default -> throw error("Unknown destination: " + name);
        };
        boolean under = name.equals("underworld");
        for (int radius = 0; radius <= 128; radius += 4)
            for (int z = -radius; z <= radius; z += 4)
                for (int dx = -radius; dx <= radius; dx += 4) {
                    if (radius > 0 && Math.abs(z) != radius && Math.abs(dx) != radius) continue;
                    int x = center + dx, targetZ = name.equals("mist") ? MistRegion.CENTER_Z + z : z;
                    if (name.equals("amplified") && !AmplifiedTerrain.contains(x, targetZ)) continue;
                    if (!world.getWorldBorder().isWithinBounds(new BlockPos(x, 0, targetZ))) continue;
                    world.getChunk(x >> 4, targetZ >> 4);
                    int top = under
                            ? UnstableNether.UNDERWORLD_TOP - 1
                            : world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, targetZ);
                    int bottom = under ? world.getMinY() : top;
                    for (int y = top; y >= bottom; y--) {
                        var feet = new BlockPos(x, y, targetZ);
                        if (!world.getBlockState(feet).isAir() || !world.getBlockState(feet.above()).isAir())
                            continue;
                        var floor = world.getBlockState(feet.below());
                        if (floor.isFaceSturdy(world, feet.below(), Direction.UP)
                                || (name.equals("ocean") && floor.is(Blocks.WATER))) return feet;
                    }
                }
        throw error("No safe landing found in " + name + ".");
    }
}
