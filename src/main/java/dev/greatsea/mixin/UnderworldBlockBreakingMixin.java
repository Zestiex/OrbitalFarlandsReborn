package dev.greatsea.mixin;

import dev.greatsea.UnderworldProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Authoritative rejection also covers tagged tools and forged mining packets. */
@Mixin(ServerPlayerGameMode.class)
public abstract class UnderworldBlockBreakingMixin {
    @Shadow @Final protected ServerPlayer player;

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
    private void greatsea$rejectUnderworldMining(
            BlockPos pos,
            ServerboundPlayerActionPacket.Action action,
            Direction side,
            int worldHeight,
            int sequence,
            CallbackInfo ci) {
        if (!UnderworldProtection.protectedPlayer(player)) return;
        if (player.connection != null) player.connection.send(new ClientboundBlockUpdatePacket(player.level(), pos));
        ci.cancel();
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void greatsea$rejectUnderworldBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (UnderworldProtection.protectedPlayer(player)) cir.setReturnValue(false);
    }
}
