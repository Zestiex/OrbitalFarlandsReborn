package dev.greatsea.mixin;

import dev.greatsea.ForbiddenWorldBlocks;
import dev.greatsea.MistRegion;
import dev.greatsea.MistTerrain;
import dev.greatsea.OrbitalRuntime;
import dev.greatsea.UnstableMobSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class ForbiddenWorldChunkBlocksMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void unstableterrain$orbitalDamage(
            BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> result) {
        if (state.isAir()
                && (flags & Block.UPDATE_MOVE_BY_PISTON) == 0
                && result.getReturnValue() != null
                && !result.getReturnValue().isAir()
                && ((LevelChunk) (Object) this).getLevel() instanceof ServerLevel world)
            OrbitalRuntime.blockBroken(world, pos);
    }

    @ModifyVariable(method = "setBlockState", at = @At("HEAD"), argsOnly = true)
    private BlockState unstableterrain$filter(BlockState state, BlockPos pos, BlockState original, int flags) {
        var world = ((LevelChunk) (Object) this).getLevel();
        if (world instanceof ServerLevel server
                && MistRegion.active(server)
                && MistRegion.frost(server.getSeed(), pos.getX(), pos.getZ())) state = MistTerrain.frozen(state);
        return world instanceof ServerLevel server
                        && UnstableMobSpawns.supported(server)
                        && ForbiddenWorldBlocks.ominousVault(state)
                        && !ForbiddenWorldBlocks.allowsOminous(server, pos.getX(), pos.getZ())
                ? Blocks.AIR.defaultBlockState()
                : state;
    }
}
