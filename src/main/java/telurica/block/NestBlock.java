package telurica.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BuddingAmethystBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import telurica.registry.ModRegistry;

/** Where telurite grows. Unlike the heart of a geode, it can be made, moved and put next to a machine. */
public final class NestBlock extends Block {
    public NestBlock(Properties p) {
        super(p);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextInt(5) != 0) return;
        var side = Direction.getRandom(random);
        var at = pos.relative(side);
        var there = level.getBlockState(at);
        Block next = null;
        if (BuddingAmethystBlock.canClusterGrowAtState(there)) next = ModRegistry.BUDS[0].get();
        else for (int i = 0; i < 3; i++)
            if (there.is(ModRegistry.BUDS[i].get()) && there.getValue(AmethystClusterBlock.FACING) == side) next = ModRegistry.BUDS[i + 1].get();
        if (next != null) level.setBlockAndUpdate(at, next.defaultBlockState().setValue(AmethystClusterBlock.FACING, side).setValue(AmethystClusterBlock.WATERLOGGED, there.getFluidState().getType() == Fluids.WATER));
    }
}
