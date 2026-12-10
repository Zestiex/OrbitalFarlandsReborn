package dev.greatsea.mixin;

import dev.greatsea.ForbiddenWorldBlocks;
import dev.greatsea.SeaGeneration;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class WorldChunkMixin {
    @Inject(
            method = "<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)V",
            at = @At("TAIL"))
    private void greatsea$preservation(
            ServerLevel world, ProtoChunk proto, LevelChunk.PostLoadProcessor loader, CallbackInfo ci) {
        SeaGeneration.copyPreserved(proto, (LevelChunk) (Object) this);
        ForbiddenWorldBlocks.removeGenerated(world, (LevelChunk) (Object) this);
    }
}
