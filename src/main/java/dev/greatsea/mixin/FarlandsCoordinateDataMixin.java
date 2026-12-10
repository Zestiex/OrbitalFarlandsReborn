package dev.greatsea.mixin;

import dev.greatsea.FarlandsCoordinateData;
import dev.greatsea.FarlandsCoordinates;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class FarlandsCoordinateDataMixin implements FarlandsCoordinateData {
    @Unique private FarlandsCoordinates.Origin greatsea$displayOrigin;

    @Override
    public FarlandsCoordinates.Origin greatsea$coordinateOrigin() {
        return greatsea$displayOrigin;
    }

    @Override
    public void greatsea$coordinateOrigin(FarlandsCoordinates.Origin origin) {
        greatsea$displayOrigin = origin;
    }

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
    private void greatsea$loadCoordinates(ValueInput view, CallbackInfo ci) {
        greatsea$displayOrigin = view.getBooleanOr("unstableterrain.FarlandsCoordinateOrigin", false)
                ? new FarlandsCoordinates.Origin(
                        view.getLongOr("unstableterrain.FarlandsOriginX", 0),
                        view.getLongOr("unstableterrain.FarlandsOriginZ", 0))
                : null;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
    private void greatsea$saveCoordinates(ValueOutput view, CallbackInfo ci) {
        view.putBoolean("unstableterrain.FarlandsCoordinateOrigin", greatsea$displayOrigin != null);
        if (greatsea$displayOrigin != null) {
            view.putLong("unstableterrain.FarlandsOriginX", greatsea$displayOrigin.x());
            view.putLong("unstableterrain.FarlandsOriginZ", greatsea$displayOrigin.z());
        }
    }
}
