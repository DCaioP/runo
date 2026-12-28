package runo.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BuddingAmethystBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import runo.registry.ModRegistry;

/** Where telurite grows. Unlike the heart of a geode, it can be made, moved and put next to a machine. */
public final class NestBlock extends Block {
    public NestBlock(Properties p) {
        super(p);
    }

    /** Now and then it sings, for whoever is near. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(90) == 0) level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, ModRegistry.SOUND_GEODE.get(), SoundSource.BLOCKS, 0.7f, 1, false);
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
