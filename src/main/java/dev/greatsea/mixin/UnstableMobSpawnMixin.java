package dev.greatsea.mixin;

import dev.greatsea.UnstableMobSpawns;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class UnstableMobSpawnMixin {
    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void unstableterrain$rareSpawn(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!UnstableMobSpawns.allow((ServerLevel) (Object) this, entity)) cir.setReturnValue(false);
    }

    // New entities stored in generation chunks use this path, unlike legacy/load entity paths.
    @ModifyVariable(method = "addWorldGenChunkEntities", at = @At("HEAD"), argsOnly = true)
    private Stream<Entity> unstableterrain$rareGeneration(Stream<Entity> entities) {
        return entities.filter(entity -> UnstableMobSpawns.allow((ServerLevel) (Object) this, entity));
    }
}
