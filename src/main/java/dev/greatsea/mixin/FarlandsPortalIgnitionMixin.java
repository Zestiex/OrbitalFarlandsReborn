package dev.greatsea.mixin;

import dev.greatsea.OrbitalRuntime;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.portal.PortalShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PortalShape.class)
public abstract class FarlandsPortalIgnitionMixin {
    @Inject(method = "findEmptyPortalShape", at = @At("HEAD"), cancellable = true)
    private static void greatsea$denyFarlandsIgnition(
            LevelAccessor world, BlockPos pos, Direction.Axis axis, CallbackInfoReturnable<Optional<PortalShape>> cir) {
        if (world instanceof ServerLevel server && OrbitalRuntime.blocksPortal(server, pos.getX(), pos.getZ()))
            cir.setReturnValue(Optional.empty());
    }
}
