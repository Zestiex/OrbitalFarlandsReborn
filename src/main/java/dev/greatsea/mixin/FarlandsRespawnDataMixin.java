package dev.greatsea.mixin;

import dev.greatsea.FarlandsData;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class FarlandsRespawnDataMixin {
    @Inject(method = "restoreFrom", at = @At("RETURN"))
    private void greatsea$copyFarlandsInventory(ServerPlayer oldPlayer, boolean alive, CallbackInfo ci) {
        ((FarlandsData) this).greatsea$copyFarlandsData((FarlandsData) oldPlayer);
    }
}
