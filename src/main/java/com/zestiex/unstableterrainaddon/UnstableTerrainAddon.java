package com.zestiex.unstableterrainaddon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.nio.file.Path;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class UnstableTerrainAddon implements ModInitializer {
    public static final String MOD_ID = "unstableterrainaddon";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static volatile AddonConfig config = new AddonConfig();
    private static volatile AddonConfig.RegionBounds bounds = AddonConfig.RegionBounds.defaults();

    @Override
    public void onInitialize() {
        reloadConfig();

        ServerChunkEvents.CHUNK_LOAD.register((world, chunk, generated) -> {
            if (!generated) return;
            try {
                SpokelandsBridgesBottomFix.onChunkLoad(world, chunk, config, bounds);
            } catch (Throwable t) {
                LOGGER.error("Failed to apply Spokelands Bridges bottom fix to chunk ({}, {})",
                        chunk.getPos().x(), chunk.getPos().z(), t);
            }
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                registerCommands(dispatcher));

        LOGGER.info(
                "Unstable Terrain Addon loaded (Spokelands Bridges bottom fix: floor={}, stalagmites={}, plainsHouses={}, entryBoundary={}, bridges={}..{}).",
                config.bottomFloorEnabled,
                config.stalagmitesEnabled,
                config.plainsVillageHousesEnabled,
                bounds.entryBoundary(),
                bounds.bridgesStart(),
                bounds.bridgesEnd());
    }

    public static void reloadConfig() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        config = AddonConfig.load(configDir);
        bounds = AddonConfig.RegionBounds.load(configDir);
    }

    public static AddonConfig config() {
        return config;
    }

    public static AddonConfig.RegionBounds bounds() {
        return bounds;
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("unstableterrainaddon")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> status(ctx.getSource()))
                .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
                .then(Commands.literal("reload").executes(ctx -> {
                    reloadConfig();
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "Reloaded Unstable Terrain Addon config (floor=" + config.bottomFloorEnabled
                                    + ", stalagmites=" + config.stalagmitesEnabled
                                    + ", plainsHouses=" + config.plainsVillageHousesEnabled
                                    + ", bridges=" + bounds.bridgesStart() + ".." + bounds.bridgesEnd() + ")."), false);
                    return 1;
                }))
                .then(Commands.literal("fixchunk").executes(ctx -> fixCurrentChunk(ctx.getSource())))
                .then(Commands.literal("fixarea")
                        .executes(ctx -> fixArea(ctx.getSource(), 2))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 4))
                                .executes(ctx -> fixArea(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius"))))));
    }

    private static int status(CommandSourceStack source) {
        ServerLevel world = source.getLevel();
        int x = (int) Math.floor(source.getPosition().x);
        int z = (int) Math.floor(source.getPosition().z);
        boolean unstable = SpokelandsBridgesLocator.isUnstableOverworld(world);
        boolean inBridges = unstable && SpokelandsBridgesLocator.isBridgesRegion(bounds, x, z);
        source.sendSuccess(() -> Component.literal(
                "Unstable Terrain Addon: enabled=" + config.enabled
                        + ", bottomFloor=" + config.bottomFloorEnabled
                        + ", stalagmites=" + config.stalagmitesEnabled
                        + ", plainsHouses=" + config.plainsVillageHousesEnabled
                        + ", unstableOverworld=" + unstable
                        + ", inSpokelandsBridges=" + inBridges
                        + " (depth=" + SpokelandsBridgesLocator.depth(bounds, x, z)
                        + ", bridgesRange=" + bounds.bridgesStart() + ".." + bounds.bridgesEnd() + ")."),
                false);
        return 1;
    }

    private static int fixCurrentChunk(CommandSourceStack source) {
        ServerLevel world = source.getLevel();
        int x = (int) Math.floor(source.getPosition().x);
        int z = (int) Math.floor(source.getPosition().z);
        LevelChunk chunk = world.getChunk(x >> 4, z >> 4);
        if (!SpokelandsBridgesLocator.isBridgesChunk(world, chunk, bounds)) {
            source.sendFailure(Component.literal("Current chunk is not inside Unstable Terrain's Spokelands Bridges region."));
            return 0;
        }
        SpokelandsBridgesBottomFix.Result result = SpokelandsBridgesBottomFix.apply(ChunkView.of(chunk), world.getSeed(), config);
        refreshChunkForWatchers(world, chunk);
        source.sendSuccess(() -> Component.literal(
                "Applied Spokelands Bridges bottom fix to chunk (" + chunk.getPos().x() + ", " + chunk.getPos().z()
                        + "): floorFilled=" + result.floorFilled()
                        + ", housePlaced=" + result.housePlaced()
                        + ", stalagmites=" + result.stalagmiteColumns() + "."),
                false);
        return 1;
    }

    private static int fixArea(CommandSourceStack source, int radius) {
        ServerLevel world = source.getLevel();
        int centerChunkX = ((int) Math.floor(source.getPosition().x)) >> 4;
        int centerChunkZ = ((int) Math.floor(source.getPosition().z)) >> 4;
        int fixed = 0;
        int houses = 0;
        int stalagmites = 0;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                LevelChunk chunk = world.getChunk(centerChunkX + dx, centerChunkZ + dz);
                if (!SpokelandsBridgesLocator.isBridgesChunk(world, chunk, bounds)) continue;
                SpokelandsBridgesBottomFix.Result res =
                        SpokelandsBridgesBottomFix.apply(ChunkView.of(chunk), world.getSeed(), config);
                refreshChunkForWatchers(world, chunk);
                fixed++;
                if (res.housePlaced()) houses++;
                stalagmites += res.stalagmiteColumns();
            }
        }
        if (fixed == 0) {
            source.sendFailure(Component.literal("No Spokelands Bridges chunks found within radius " + radius + "."));
            return 0;
        }
        int totalChunks = fixed;
        int totalHouses = houses;
        int totalStalagmites = stalagmites;
        source.sendSuccess(() -> Component.literal(
                "Applied Spokelands Bridges bottom fix to " + totalChunks + " chunks: housesPlaced=" + totalHouses
                        + ", stalagmiteColumns=" + totalStalagmites + "."),
                false);
        return totalChunks;
    }

    private static void refreshChunkForWatchers(ServerLevel world, LevelChunk chunk) {
        var watchers = world.getChunkSource().chunkMap.getPlayers(chunk.getPos(), false);
        if (watchers.isEmpty()) return;
        var packet = new ClientboundLevelChunkWithLightPacket(chunk, world.getLightEngine(), null, null);
        for (ServerPlayer player : watchers) {
            player.connection.send(packet);
        }
    }
}
