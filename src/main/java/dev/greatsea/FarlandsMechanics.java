package dev.greatsea;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;

/** Farlands mechanics are coordinate-scoped within the existing Overworld. */
public final class FarlandsMechanics {
    private FarlandsMechanics() {}

    public static boolean fireworksDisabled(Player player) {
        if (!FarlandsWorld.activePlayer(player)) return false;
        return player.level() instanceof ServerLevel &&
                !GameplaySettings.Rule.FARLANDS_FIREWORKS.enabled() &&
                FarlandsWorld.depth(player.getX(), player.getZ()) >= GreatSea.FARLANDS.fireworkDisableDepth;
    }

    public static boolean closeRegionMenu(ServerPlayer player, boolean previousFarlands, boolean currentFarlands) {
        if (previousFarlands == currentFarlands || player.containerMenu == player.inventoryMenu) return false;
        player.closeContainer();
        return true;
    }

    public static boolean closeStaleEnderMenu(ServerPlayer player) {
        if (!(player.containerMenu instanceof ChestMenu menu) ||
                !(menu.getContainer() instanceof PlayerEnderChestContainer inventory) ||
                inventory == player.getEnderChestInventory()) {
            return false;
        }
        player.closeContainer();
        return true;
    }
}
