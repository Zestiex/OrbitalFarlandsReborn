package dev.greatsea;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Personal weather, authoritative shelter state, and vanilla-client Mist view-distance clamping. */
public final class MistEffects {
    public record State(float snow, float fog, boolean sheltered, boolean cave) {}

    private static final Map<ServerPlayer, State> STATES = new WeakHashMap<>();

    private MistEffects() {}

    public static void clear() {
        STATES.clear();
    }

    public static State state(ServerPlayer p) {
        return STATES.getOrDefault(p, new State(0, 0, false, false));
    }

    /** Clamps view distance for vanilla clients inside unsheltered Mist so real fog attenuation applies. */
    public static int clampedViewDistance(ServerPlayer player, int requested) {
        State s = STATES.get(player);
        if (s == null || s.fog() <= 0 || MistNetwork.hasClientSupport(player)) return requested;
        int mistChunks = Math.max(2, (int) Math.ceil(MistRegion.FOG_END / 16.0));
        int blended = (int) Math.round(requested + (mistChunks - requested) * s.fog());
        return Math.max(2, Math.min(requested, blended));
    }

    public static void update(ServerPlayer player) {
        var world = player.level();
        if (world.getGameTime() % 10 != 0) return;
        float strength = MistRegion.active(world) ? (float) MistRegion.strength(player.getX(), player.getZ()) : 0;
        var previous = STATES.get(player);
        if (strength == 0 && previous == null) return;
        boolean shelter = strength > 0 && MistShelter.inside(world, player.blockPosition());
        boolean cave = strength > 0 && !shelter && world.getBrightness(LightLayer.SKY, player.blockPosition()) < 3;
        var state = new State(strength, shelter ? 0 : strength, shelter, cave);
        if (previous == null || !state.equals(previous) || world.getGameTime() % 20 == 0) {
            MistNetwork.send(player, state);
        }
        if (strength > 0) {
            if (previous == null || previous.snow() == 0) {
                player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.START_RAINING, 0));
            }
            if (world.getGameTime() % 20 == 0 || previous == null) {
                player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, strength));
                player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, 0));
                int x = player.getBlockX() + world.getRandom().nextInt(49) - 24;
                int z = player.getBlockZ() + world.getRandom().nextInt(49) - 24;
                if (MistRegion.frost(world.getSeed(), x, z) && world.isLoaded(new BlockPos(x, world.getMinY(), z))) {
                    var pos = new BlockPos(x, world.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
                    var snow = Blocks.SNOW.defaultBlockState();
                    if (world.getBlockState(pos).isAir() && snow.canSurvive(world, pos)) {
                        world.setBlock(pos, snow, 3);
                    }
                }
            }
            STATES.put(player, state);
            if (previous == null || previous.fog() != state.fog()) {
                player.level().getChunkSource().chunkMap.move(player);
            }
        } else {
            player.connection.send(new ClientboundGameEventPacket(
                    world.isRaining() ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING, 0));
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, world.getRainLevel(1)));
            player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, world.getThunderLevel(1)));
            STATES.remove(player);
            if (previous != null && previous.fog() > 0) {
                player.level().getChunkSource().chunkMap.move(player);
            }
        }
    }
}
