package dev.greatsea.mixin;

import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accessor for server player game mode field. */
@Mixin(ServerPlayerGameMode.class)
public interface UnderworldInteractionManagerAccessor {
    @Accessor("gameModeForPlayer")
    void greatsea$setVerificationGameMode(GameType gameMode);
}
