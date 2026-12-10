package dev.greatsea;

import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Server-authoritative display frame for the continuous Overworld Farlands. */
public final class FarlandsCoordinates {
    public record Origin(long x, long z) {}

    public record Payload(boolean active, long originX, long originZ, int entryBoundary, int fireworkDisableDepth) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Payload> ID =
                new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("unstableterrain", "farlands_coordinates"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeBoolean(value.active());
                    buf.writeLong(value.originX());
                    buf.writeLong(value.originZ());
                    buf.writeVarInt(value.entryBoundary());
                    buf.writeVarInt(value.fireworkDisableDepth());
                },
                buf -> new Payload(buf.readBoolean(), buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readVarInt())
        );

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    private static final Map<ServerPlayer, Payload> SENT = new WeakHashMap<>();

    private FarlandsCoordinates() {}

    public static void initialize() {
        PayloadTypeRegistry.clientboundPlay().register(Payload.ID, Payload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) update(player, false);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> update(handler.player, true));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SENT.remove(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SENT.clear());
    }

    private static void update(ServerPlayer player, boolean force) {
        boolean active = FarlandsWorld.activePlayer(player);
        FarlandsCoordinateData data = (FarlandsCoordinateData) player;
        Origin origin = data.greatsea$coordinateOrigin();
        if (active && origin == null) {
            origin = entryOrigin(player.getX(), player.getZ(), GreatSea.FARLANDS.entryBoundary);
            data.greatsea$coordinateOrigin(origin);
        } else if (!active && origin != null) {
            data.greatsea$coordinateOrigin(null);
            origin = null;
        }
        int boostLimit = GameplaySettings.Rule.FARLANDS_FIREWORKS.enabled() ? Integer.MAX_VALUE : GreatSea.FARLANDS.fireworkDisableDepth;
        Payload packet = new Payload(active, origin == null ? 0 : origin.x(), origin == null ? 0 : origin.z(),
                GreatSea.FARLANDS.entryBoundary, boostLimit);
        if (force || !packet.equals(SENT.get(player))) {
            SENT.put(player, packet);
            if (ServerPlayNetworking.canSend(player, Payload.ID)) {
                ServerPlayNetworking.send(player, packet);
            }
        }
    }

    /** The crossed border is zero; the entry tangent is the other zero. Preserve axis signs. */
    public static Origin entryOrigin(double x, double z, int boundary) {
        return Math.abs(x) >= Math.abs(z)
                ? new Origin(x < 0 ? -boundary : boundary, (long) Math.floor(z))
                : new Origin((long) Math.floor(x), z < 0 ? -boundary : boundary);
    }
}
