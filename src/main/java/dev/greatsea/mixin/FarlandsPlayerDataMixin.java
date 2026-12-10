package dev.greatsea.mixin;

import dev.greatsea.FarlandsData;
import dev.greatsea.FarlandsWorld;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla EnderItems remains untouched; both inventories are serialized on every save. */
@Mixin(Player.class)
public abstract class FarlandsPlayerDataMixin implements FarlandsData {
    @Unique private final PlayerEnderChestContainer greatsea$farlandsChest = new PlayerEnderChestContainer();
    @Unique private static final String greatsea$CHEST_KEY = "unstableterrain.FarlandsEnderItems";

    @Override
    public PlayerEnderChestContainer greatsea$farlandsEnderChest() {
        return greatsea$farlandsChest;
    }

    @Override
    public void greatsea$copyFarlandsData(FarlandsData source) {
        var inventory = source.greatsea$farlandsEnderChest();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            greatsea$farlandsChest.setItem(slot, inventory.getItem(slot).copy());
    }

    @Inject(method = "getEnderChestInventory", at = @At("HEAD"), cancellable = true)
    private void greatsea$activeEnderChest(CallbackInfoReturnable<PlayerEnderChestContainer> cir) {
        if (FarlandsWorld.activePlayer((Player) (Object) this)) cir.setReturnValue(greatsea$farlandsChest);
    }

    @Inject(method = "getSlot", at = @At("HEAD"), cancellable = true)
    private void greatsea$activeEnderSlot(int mappedIndex, CallbackInfoReturnable<SlotAccess> cir) {
        int slot = mappedIndex - Player.ENDER_SLOT_OFFSET;
        if (slot >= 0
                && slot < greatsea$farlandsChest.getContainerSize()
                && FarlandsWorld.activePlayer((Player) (Object) this))
            cir.setReturnValue(greatsea$farlandsChest.getSlot(slot));
    }

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"))
    private void greatsea$loadFarlandsData(ValueInput view, CallbackInfo ci) {
        greatsea$farlandsChest.fromSlots(view.listOrEmpty(greatsea$CHEST_KEY, ItemStackWithSlot.CODEC));
    }

    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"))
    private void greatsea$saveFarlandsData(ValueOutput view, CallbackInfo ci) {
        greatsea$farlandsChest.storeAsSlots(view.list(greatsea$CHEST_KEY, ItemStackWithSlot.CODEC));
    }
}
