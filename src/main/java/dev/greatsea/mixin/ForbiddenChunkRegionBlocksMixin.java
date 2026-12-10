package dev.greatsea.mixin;

import dev.greatsea.ForbiddenWorldBlocks;
import dev.greatsea.GeneratedIcePolicy;
import dev.greatsea.UnstableMobSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(WorldGenRegion.class)
public abstract class ForbiddenChunkRegionBlocksMixin {
    @ModifyVariable(method = "setBlock", at = @At("HEAD"), argsOnly = true)
    private BlockState unstableterrain$filter(
            BlockState state, BlockPos pos, BlockState original, int flags, int maxUpdateDepth) {
        WorldGenRegion region = (WorldGenRegion) (Object) this;
        var world = region.getLevel();
        if (!UnstableMobSpawns.supported(world)) return state;
        return ForbiddenWorldBlocks.generated(world, pos, GeneratedIcePolicy.generated(region, pos, state));
    }
}
