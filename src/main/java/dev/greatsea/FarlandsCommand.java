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

/** Operator navigation within the existing Overworld; generation is unchanged. */
public final class FarlandsCommand {
    private static final String[] NAMES = {
        "plains", "repeating", "floating", "gravel", "spikes", "gravel_after_spikes", "split", "cherry",
        "plains_hills", "sand_dunes", "sand_farlands", "corrupted", "orbitals", "chunks", "decay", "water", "skygrid"
    };
    private static final String[] LABELS = {
        "Farlands Plains", "Repeating Lands", "Floating Islands", "Gravel Lands", "Spike Lands",
        "Gravel Lands After Spikes", "Split Lands", "Cherry Grove", "Plains Hills", "Sand Dunes",
        "Sand Farlands", "Corrupted Farlands", "Classic Farlands / Orbitals", "Chunks",
        "Corrupting Repeating Chunks", "Water", "SkyGrid"
    };

    private FarlandsCommand() {}

    private static CommandSyntaxException error(String message) {
        return new SimpleCommandExceptionType(Component.literal(message)).create();
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("farlands")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(context -> list(context.getSource()));
        root.then(Commands.literal("list").executes(context -> list(context.getSource())));
        for (var stage : FarlandsTerrain.Stage.values()) {
            root.then(Commands.literal(NAMES[stage.ordinal()])
                    .executes(context -> teleport(context.getSource(), stage)));
        }
        dispatcher.register(root);
    }

    private static int list(CommandSourceStack source) {
        var message = new StringBuilder("/farlands <name> — use Tab to choose a region:");
        for (var stage : FarlandsTerrain.Stage.values()) message.append('\n').append(NAMES[stage.ordinal()]);
        source.sendSuccess(() -> Component.literal(message.toString()), false);
        return 1;
    }

    private static int teleport(CommandSourceStack source, FarlandsTerrain.Stage stage) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var world = source.getServer().overworld();
        if (!FarlandsWorld.supported(world))
            throw error("Farlands teleport requires an Unstable world with Farlands enabled.");
        var feet = destination(world, stage);
        if (!player.teleportTo(
                world, feet.getX() + .5, feet.getY(), feet.getZ() + .5, Set.of(), player.getYRot(), player.getXRot(), true))
            throw error("Could not teleport to " + LABELS[stage.ordinal()] + ".");
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.stopFallFlying();
        player.closeContainer();
        source.sendSuccess(
                () -> Component.literal("Teleported to " + LABELS[stage.ordinal()] + " (" + (stage.ordinal() + 1) + "/17)."),
                false);
        return 1;
    }

    /** Checks actual generated blocks, including saved edits, before selecting a landing. */
    public static BlockPos destination(ServerLevel world, FarlandsTerrain.Stage stage) throws CommandSyntaxException {
        long center = (long) GreatSea.FARLANDS.entryBoundary + FarlandsTerrain.start(stage);
        if (stage == FarlandsTerrain.Stage.ORBITALS) {
            if (StructurePolicy.enabled()) {
                var platform = FarlandsOrbitals.controlLanding(world.getSeed());
                if (world.getWorldBorder().isWithinBounds(platform)
                        && world.getBlockState(platform).isAir()
                        && world.getBlockState(platform.above()).isAir()
                        && world.getBlockState(platform.below()).is(Blocks.GLASS)) return platform;
            }
            center = (long) GreatSea.FARLANDS.entryBoundary
                    + FarlandsOrbitals.center()
                    - FarlandsOrbitals.length(world.getSeed()) / 2
                    - 24;
        }
        if (stage == FarlandsTerrain.Stage.SPLIT)
            center = (long) GreatSea.FARLANDS.entryBoundary + FarlandsTemple.center() - 180;
        if (center > 29_999_872L)
            throw error("This region is beyond Minecraft's coordinate limit; adjust the Farlands distances.");
        int step = stage == FarlandsTerrain.Stage.SKYGRID ? 1 : 4;
        int x = step == 1 ? (int) center : ((int) center + 3) & ~3;
        // Skygrid starts on its own six-block lattice, independent of chunk alignment.
        // Search actual columns so saved edits and irregular grid intervals are respected.
        for (int radius = 0; radius <= 128; radius += step) {
            for (int dz = -radius; dz <= radius; dz += step)
                for (int dx = -radius; dx <= radius; dx += step) {
                    if (radius > 0 && Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                    int px = x + dx;
                    int pz = stage == FarlandsTerrain.Stage.ORBITALS && StructurePolicy.enabled()
                            ? FarlandsOrbitals.tangentOrigin() + dz
                            : dz;
                    if (FarlandsTerrain.stage(px, pz) != stage
                            || !world.getWorldBorder().isWithinBounds(new BlockPos(px, 0, pz))) continue;
                    world.getChunk(px >> 4, pz >> 4);
                    int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
                    if (y <= world.getMinY() || y >= world.getMaxY()) continue;
                    var feet = new BlockPos(px, y, pz);
                    if (!world.getBlockState(feet).isAir() || !world.getBlockState(feet.above()).isAir()) continue;
                    var floor = world.getBlockState(feet.below());
                    boolean water = stage == FarlandsTerrain.Stage.WATER && floor.is(Blocks.WATER);
                    if (water || floor.isFaceSturdy(world, feet.below(), Direction.UP)) return feet;
                }
        }
        throw error("No clear landing found in " + LABELS[stage.ordinal()] + "; teleport cancelled.");
    }
}
