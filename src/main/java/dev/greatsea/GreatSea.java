package dev.greatsea;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class GreatSea implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("unstableterrain");
    public static SeaConfig CONFIG = new SeaConfig();
    public static FarlandsConfig FARLANDS = new FarlandsConfig();

    @Override
    public void onInitialize() {
        UnstableNether.initialize();
        CONFIG = SeaConfig.load();
        FARLANDS = FarlandsConfig.load();
        GameplaySettings.initialize(FabricLoader.getInstance().getConfigDir());
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            server.registryAccess()
                    .lookupOrThrow(Registries.NOISE_SETTINGS)
                    .get(UnstableWorldGen.SETTINGS)
                    .ifPresent(UnstableWorldGen::register);
            var registry = server.registryAccess().lookupOrThrow(Registries.BIOME);
            FarlandsBiomes.registerBiomes(registry);
            MistBiomes.registerBiomes(registry);
        });
        FarlandsCoordinates.initialize();
        MistNetwork.initialize();
        UnderworldGameMode.initialize();
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            OrbitalRuntime.stopped(server);
            UnstableWorldGen.clear();
            FarlandsBiomes.clear();
            MistBiomes.clear();
            MistEffects.clear();
            SpokelandsDarkness.clear();
            VanillaOceanTerrain.clear();
            VanillaSkylands.clear();
            SeaGeneration.clear();
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (player instanceof ServerPlayer serverPlayer)
                OrbitalRuntime.useBlock(serverPlayer, hand, hit.getBlockPos());
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            OrbitalRuntime.tick(server);
            for (var player : server.getPlayerList().getPlayers()) {
                SpokelandsDarkness.update(player);
                MistEffects.update(player);
            }
        });
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registries, environment) -> FarlandsCommand.register(dispatcher));
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registries, environment) -> SpokelandsCommand.register(dispatcher));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                dispatcher.register(Commands.literal("unstableterrain")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> {
                            var source = context.getSource();
                            int x = (int) source.getPosition().x, z = (int) source.getPosition().z;
                            boolean unstable = FarlandsWorld.supported(source.getLevel());
                            source.sendSuccess(
                                    () -> Component.literal(!unstable
                                            ? "Unstable Terrain is inactive here; select Unstable in World Type."
                                            : FarlandsWorld.contains(x, z)
                                                    ? (SpokelandsTerrain.contains(x, z)
                                                                    ? "Spokelands: " + SpokelandsTerrain.region(x, z)
                                                                    : "Farlands: " + FarlandsTerrain.stage(x, z))
                                                            + "; depth="
                                                            + (int) FarlandsWorld.depth(x, z)
                                                            + "; "
                                                            + (GameplaySettings.Rule.FARLANDS_FIREWORKS.enabled()
                                                                    ? "firework boosts are allowed"
                                                                    : "firework boost stops at depth "
                                                                            + FARLANDS.fireworkDisableDepth)
                                                            + ". Physical map coordinates remain unchanged."
                                                    : "Unstable Terrain: Mist, Great Sea, Underworld and Farlands. Farlands begins at |X| or |Z| "
                                                            + FARLANDS.entryBoundary
                                                            + "."),
                                    false);
                            return 1;
                        })
                        .then(Commands.literal("orbitalpull")
                                .executes(c -> OrbitalRuntime.simulatePull(c.getSource().getPlayerOrException())))
                        .then(GameplayCommands.settings(
                                GameplaySettings.current(),
                                (source, message) -> source.sendSuccess(() -> Component.literal(message), false)))));
        LOGGER.info(
                "Great Sea: Unstable world type only; rounded square ring {}..{}, water Y={}, native ocean floor centered near Y={}",
                CONFIG.innerBoundary,
                CONFIG.outerBoundary,
                CONFIG.seaLevel,
                (CONFIG.minFloorY + CONFIG.maxFloorY) / 2.0);
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registries, environment) -> RegionCommands.register(dispatcher));
        ServerChunkEvents.CHUNK_LOAD.register(
                (world, chunk, generated) -> ForbiddenWorldBlocks.removeSavedVaults(world, chunk));
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!UnstableMobSpawns.allow(world, entity)) entity.discard();
        });
    }
}
