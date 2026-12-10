package dev.greatsea;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** A portable, north-facing redstone launcher pattern. */
final class PearlLauncher {
    static final BlockPos BUTTON = new BlockPos(5, 1, 3),
            BARREL = new BlockPos(1, 1, 8),
            REPEATER = new BlockPos(5, 1, 5),
            LAMP = new BlockPos(5, 1, 6),
            DISPENSER = new BlockPos(5, 1, 8),
            PAD = new BlockPos(5, 1, 2);

    private PearlLauncher() {}

    static boolean matches(ServerLevel world, BlockPos origin) {
        return world.getBlockState(origin.offset(BUTTON)).is(Blocks.POLISHED_BLACKSTONE_BUTTON)
                && world.getBlockState(origin.offset(BARREL)).is(Blocks.BARREL)
                && world.getBlockState(origin.offset(REPEATER)).is(Blocks.REPEATER)
                && world.getBlockState(origin.offset(LAMP)).is(Blocks.REDSTONE_LAMP)
                && world.getBlockState(origin.offset(DISPENSER)).is(Blocks.DISPENSER)
                && world.getBlockState(origin.offset(PAD).below()).is(Blocks.GOLD_BLOCK);
    }
}
