package dev.greatsea.mixin;

import dev.greatsea.MistRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IceBlock.class)
public abstract class MistIceMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void mist$keepIce(BlockState state, ServerLevel world, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (MistRegion.active(world) && MistRegion.frost(world.getSeed(), pos.getX(), pos.getZ())) ci.cancel();
    }
}
