package dev.greatsea.mixin;

import dev.greatsea.GreatSea;
import dev.greatsea.OceanStructures;
import dev.greatsea.SeaTerrain;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla regenerates monument room layouts when loading the start; retain the saved Y. */
@Mixin(OceanMonumentStructure.class)
public abstract class OceanMonumentStructureMixin {
    @Inject(method = "regeneratePiecesAfterLoad", at = @At("RETURN"))
    private static void greatsea$restoreFloorHeight(
            ChunkPos pos, long seed, PiecesContainer saved, CallbackInfoReturnable<PiecesContainer> cir) {
        if (!SeaTerrain.contains(GreatSea.CONFIG, pos.getMiddleBlockX(), pos.getMiddleBlockZ()) || saved.isEmpty())
            return;
        PiecesContainer rebuilt = cir.getReturnValue();
        if (rebuilt.isEmpty()) return;
        int y = saved.pieces().getFirst().getBoundingBox().minY();
        for (var piece : rebuilt.pieces())
            OceanStructures.moveMonument(piece, y - piece.getBoundingBox().minY());
    }
}
