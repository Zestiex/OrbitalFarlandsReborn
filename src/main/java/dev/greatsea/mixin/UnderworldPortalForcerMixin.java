package dev.greatsea.mixin;

import dev.greatsea.UnstableNether;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.PortalForcer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Extending the dimension must not move newly created Nether portals beneath bedrock. */
@Mixin(PortalForcer.class)
public abstract class UnderworldPortalForcerMixin {
    @Redirect(
            method = "createPortal",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getMinY()I"))
    private int greatsea$nativePortalBottom(ServerLevel world) {
        return UnstableNether.supported(world) ? 0 : world.getMinY();
    }

    @Redirect(
            method = "createPortal",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getLogicalHeight()I"))
    private int greatsea$nativePortalHeight(ServerLevel world) {
        return UnstableNether.supported(world) ? 128 : world.getLogicalHeight();
    }
}
