package dev.greatsea;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.dimension.DimensionType;

/** Region-local building rules, including the automatic Adventure mode. */
public final class UnderworldProtection {
    private static final ResourceKey<DimensionType> DIMENSION = ResourceKey.create(Registries.DIMENSION_TYPE, UnstableNether.ID);

    private UnderworldProtection() {}

    public static boolean restricted(boolean unstableNether, boolean survival, double y) {
        return unstableNether && survival && y < UnstableNether.UNDERWORLD_TOP;
    }

    public static boolean protectedPlayer(Player player) {
        if (player == null || !GameplaySettings.Rule.UNDERWORLD_ADVENTURE.enabled()) return false;
        Level world = player.level();
        return restricted(world instanceof ServerLevel && world.dimension().equals(Level.NETHER)
                        && world.dimensionTypeRegistration().is(DIMENSION),
                player.gameMode() == GameType.SURVIVAL || player.gameMode() == GameType.ADVENTURE, player.getY());
    }

    @SuppressWarnings("deprecation")
    public static boolean changesBlocks(Item item) {
        var holder = item.builtInRegistryHolder();
        return item instanceof BlockItem || item instanceof BucketItem || item instanceof BoneMealItem ||
                item instanceof FlintAndSteelItem || item instanceof FireChargeItem ||
                holder.is(ItemTags.AXES) || holder.is(ItemTags.HOES) || holder.is(ItemTags.SHOVELS) ||
                item instanceof HoneycombItem || item instanceof ShearsItem || item instanceof BrushItem;
    }

    public static boolean changesBlocks(ItemStack stack) {
        return stack.is(ItemTags.AXES) || stack.is(ItemTags.HOES) || stack.is(ItemTags.SHOVELS) ||
                changesBlocks(stack.getItem());
    }

    public static boolean changesBlockActivation(ItemStack stack, Block block) {
        return (!stack.isEmpty() && block instanceof AbstractCauldronBlock) ||
                (changesBlocks(stack) && (block instanceof PumpkinBlock ||
                        block instanceof AbstractCandleBlock || block instanceof CakeBlock ||
                        block instanceof BeehiveBlock || block instanceof FlowerPotBlock ||
                        block instanceof RespawnAnchorBlock || block instanceof ComposterBlock));
    }
}
