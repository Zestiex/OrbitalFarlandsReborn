package dev.greatsea.mixin;

import dev.greatsea.SpokelandsDecoration;
import dev.greatsea.UnstableMobSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class RainbowTreeStabilityMixin {
    private boolean stable(ServerLevel world, BlockPos pos) {
        return world.dimension() == Level.OVERWORLD
                && UnstableMobSpawns.supported(world)
                && SpokelandsDecoration.stableRainbow(world.getSeed(), pos, (BlockState) (Object) this);
    }

    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
    private void keep(
            LevelReader world,
            ScheduledTickAccess ticks,
            BlockPos pos,
            Direction direction,
            BlockPos neighbor,
            BlockState neighborState,
            RandomSource random,
            CallbackInfoReturnable<BlockState> ci) {
        if (world instanceof ServerLevel server && stable(server, pos)) ci.setReturnValue((BlockState) (Object) this);
    }

    @Inject(method = {"tick", "randomTick"}, at = @At("HEAD"), cancellable = true)
    private void tick(ServerLevel world, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (stable(world, pos)) ci.cancel();
    }
}
