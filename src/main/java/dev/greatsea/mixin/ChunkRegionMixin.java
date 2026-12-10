package dev.greatsea.mixin;

import dev.greatsea.GreatSea;
import dev.greatsea.OceanStructures;
import dev.greatsea.SeaDecoration;
import dev.greatsea.SeaGeneration;
import dev.greatsea.SeaTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Allows real ocean pieces and retained mainland features while protecting sandy slopes. */
@Mixin(WorldGenRegion.class)
public abstract class ChunkRegionMixin {
    @Inject(method = "setBlock", at = @At("HEAD"), cancellable = true)
    private void greatsea$protect(
            BlockPos pos, BlockState state, int flags, int maxUpdateDepth, CallbackInfoReturnable<Boolean> cir) {
        if (!SeaTerrain.contains(GreatSea.CONFIG, pos.getX(), pos.getZ())) return;
        var world = ((WorldGenRegion) (Object) this).getLevel();
        if (!world.dimension().equals(Level.OVERWORLD)
                || !SeaGeneration.supported(world.getChunkSource().getGenerator())) return;
        if (OceanStructures.inStructurePass() && SeaTerrain.deepFloor(GreatSea.CONFIG, world.getSeed(), pos.getX(), pos.getZ()))
            return;
        if (SeaDecoration.inOceanVegetationPass()) {
            if (!SeaDecoration.permitsOceanVegetation((WorldGenRegion) (Object) this, pos, state))
                cir.setReturnValue(false);
            return;
        }
        WorldGenRegion region = (WorldGenRegion) (Object) this;
        if (!region.ensureCanWrite(pos)) {
            cir.setReturnValue(false);
            return;
        }
        if (SeaGeneration.preservesMainland(region.getChunk(pos.getX() >> 4, pos.getZ() >> 4), pos.getX(), pos.getZ())) {
            int profile = SeaGeneration.height(world.getSeed(), pos.getX(), pos.getZ());
            if (pos.getY() > Math.max(
                            SeaGeneration.retainedCeiling(
                                    region.getChunk(pos.getX() >> 4, pos.getZ() >> 4), pos.getX(), pos.getZ()),
                            profile)
                    && state.isSolid()
                    && !state.is(BlockTags.LOGS)
                    && !state.is(BlockTags.LEAVES)) {
                cir.setReturnValue(false);
                return;
            }
            return;
        }
        cir.setReturnValue(false);
    }

    @Inject(method = "getSeaLevel", at = @At("RETURN"), cancellable = true)
    private void greatsea$structureWaterLevel(CallbackInfoReturnable<Integer> cir) {
        if (OceanStructures.inStructurePass() || SeaDecoration.inOceanVegetationPass())
            cir.setReturnValue(GreatSea.CONFIG.seaLevel);
    }
}
