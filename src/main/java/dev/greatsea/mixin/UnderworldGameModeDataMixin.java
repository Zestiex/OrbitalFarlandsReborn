package dev.greatsea.mixin;

import dev.greatsea.UnderworldGameModeData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class UnderworldGameModeDataMixin implements UnderworldGameModeData {
    @Unique private boolean greatsea$automaticUnderworldAdventure;

    @Override
    public boolean greatsea$underworldAdventure() {
        return greatsea$automaticUnderworldAdventure;
    }

    @Override
    public void greatsea$underworldAdventure(boolean automatic) {
        greatsea$automaticUnderworldAdventure = automatic;
    }

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
    private void greatsea$loadUnderworldMode(ValueInput view, CallbackInfo ci) {
        greatsea$automaticUnderworldAdventure = view.getBooleanOr("unstableterrain.UnderworldAdventure", false);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
    private void greatsea$saveUnderworldMode(ValueOutput view, CallbackInfo ci) {
        view.putBoolean("unstableterrain.UnderworldAdventure", greatsea$automaticUnderworldAdventure);
    }
}
