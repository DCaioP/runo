package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.common.IPlantable;

import java.util.List;

/** What the seed sows, and where each of them would take. */
public final class Plants {
    /** What comes up when nothing was chosen: a meadow, mostly grass. */
    public static final List<BlockState> MEADOW = List.of(Blocks.GRASS.defaultBlockState(), Blocks.DANDELION.defaultBlockState(), Blocks.TALL_GRASS.defaultBlockState(), Blocks.POPPY.defaultBlockState(),
            Blocks.GRASS.defaultBlockState(), Blocks.OXEYE_DAISY.defaultBlockState(), Blocks.FERN.defaultBlockState(), Blocks.CORNFLOWER.defaultBlockState());

    private Plants() {}

    /** Something that is put on the ground by hand and stays: no crops, which want a field, and nothing that lives in water. */
    public static boolean isPlant(BlockState s) {
        var b = s.getBlock();
        if (b instanceof CropBlock || b instanceof StemBlock || b instanceof AttachedStemBlock || b instanceof NetherWartBlock || b instanceof WaterlilyBlock || !s.getFluidState().isEmpty()) return false;
        return b instanceof BushBlock || b instanceof CactusBlock;
    }

    /** What the scythe takes. Not what is planted in rows, crops and cane, for that has an owner. */
    static boolean isWild(BlockState s) {
        return isPlant(s) || s.is(Blocks.BAMBOO) || s.is(Blocks.BAMBOO_SAPLING);
    }

    /** Every one that can be held, in the order of the game. */
    public static List<Block> all() {
        var all = new java.util.ArrayList<Block>();
        for (var i : net.minecraft.core.registries.BuiltInRegistries.ITEM) if (i instanceof net.minecraft.world.item.BlockItem b && isPlant(b.getBlock().defaultBlockState())) all.add(b.getBlock());
        return all;
    }

    public static boolean isTree(BlockState s) {
        return s.is(BlockTags.SAPLINGS) || s.getBlock() instanceof SaplingBlock;
    }

    /** As it is when it is planted, whichever half of it was touched. */
    public static BlockState young(BlockState s) {
        var y = Cost.plain(s);
        return y.hasProperty(DoublePlantBlock.HALF) ? y.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER) : y;
    }

    /** Whether it would grow on that ground. */
    public static boolean suits(BlockState plant, BlockState ground) {
        if (!(plant.getBlock() instanceof IPlantable p) || !Terrain.isGround(ground)) return false;
        return ground.canSustainPlant(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP, p);
    }

    /** Which of them comes up there: the same ones close together, as they grow, with one here and there among the others. */
    static BlockState of(List<BlockState> all, int x, int z) {
        double drift = HeightMath.noise(x * 0.17, z * 0.17, 197) * 2.2 + HeightMath.noise(x, z, 571) * 0.45;
        return all.get(Math.floorMod((int) Math.floor(drift * all.size()), all.size()));
    }
}
