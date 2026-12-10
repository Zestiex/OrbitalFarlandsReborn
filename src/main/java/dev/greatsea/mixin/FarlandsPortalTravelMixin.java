package dev.greatsea.mixin;

import dev.greatsea.OrbitalRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NetherPortalBlock.class)
public abstract class FarlandsPortalTravelMixin {
    private static boolean blocked(Level world, Entity entity, BlockPos pos) {
        return world instanceof ServerLevel server
                && (OrbitalRuntime.blocksPortal(server, pos.getX(), pos.getZ())
                        || OrbitalRuntime.blocksPortal(server, entity.getBlockX(), entity.getBlockZ()));
    }

    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$denyEntry(
            BlockState state,
            Level world,
            BlockPos pos,
            Entity entity,
            InsideBlockEffectApplier handler,
            boolean moved,
            CallbackInfo ci) {
        if (blocked(world, entity, pos)) ci.cancel();
    }

    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$denyTravel(
            ServerLevel world, Entity entity, BlockPos pos, CallbackInfoReturnable<TeleportTransition> cir) {
        if (blocked(world, entity, pos)) cir.setReturnValue(null);
    }

    @Inject(method = "getPortalDestination", at = @At("RETURN"), cancellable = true)
    private void unstableterrain$denyArrival(
            ServerLevel world, Entity entity, BlockPos pos, CallbackInfoReturnable<TeleportTransition> cir) {
        var target = cir.getReturnValue();
        if (target == null) return;
        var destination = BlockPos.containing(target.position());
        if (OrbitalRuntime.blocksPortal(target.newLevel(), destination.getX(), destination.getZ()))
            cir.setReturnValue(null);
    }
}
