package dev.greatsea.mixin;

import dev.greatsea.FarlandsMechanics;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reject stale ender-chest clicks even if movement crossed the boundary between ticks. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class FarlandsContainerPacketMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleContainerClick", at = @At("HEAD"), cancellable = true)
    private void greatsea$rejectPreviousRegionClick(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        // Vanilla reschedules Netty callbacks on the server thread; check on that invocation.
        if (player.level().getServer().isSameThread() && FarlandsMechanics.closeStaleEnderMenu(player)) ci.cancel();
    }
}
