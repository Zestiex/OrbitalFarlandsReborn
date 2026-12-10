package dev.greatsea;

import net.minecraft.world.inventory.PlayerEnderChestContainer;

/** The independently saved Farlands chest never replaces the normal chest field. */
public interface FarlandsData {
    PlayerEnderChestContainer greatsea$farlandsEnderChest();
    void greatsea$copyFarlandsData(FarlandsData source);
}
