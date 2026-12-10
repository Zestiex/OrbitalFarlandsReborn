package dev.greatsea;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class MistNetwork {
    public record Payload(float snow, float fog, boolean sheltered, boolean cave) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Payload> ID =
                new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("unstableterrain", "mist"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.of(
                (b, p) -> {
                    b.writeFloat(p.snow());
                    b.writeFloat(p.fog());
                    b.writeBoolean(p.sheltered());
                    b.writeBoolean(p.cave());
                },
                b -> new Payload(b.readFloat(), b.readFloat(), b.readBoolean(), b.readBoolean())
        );

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    private MistNetwork() {}

    public static void initialize() {
        PayloadTypeRegistry.clientboundPlay().register(Payload.ID, Payload.CODEC);
    }

    public static boolean hasClientSupport(ServerPlayer p) {
        return ServerPlayNetworking.canSend(p, Payload.ID);
    }

    public static void send(ServerPlayer p, MistEffects.State s) {
        if (ServerPlayNetworking.canSend(p, Payload.ID)) {
            ServerPlayNetworking.send(p, new Payload(s.snow(), s.fog(), s.sheltered(), s.cave()));
        }
    }
}
