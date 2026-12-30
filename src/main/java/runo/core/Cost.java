package runo.core;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.List;
import java.util.Map;

/** The first law in numbers: which items a block state is worth. */
public final class Cost {
    /** @param free the state comes along with another block (upper half of a door) and is never charged */
    public record Price(ItemStack item, boolean free) {
        public boolean impossible() {
            return !free && item.isEmpty();
        }
    }

    private static final Price FREE = new Price(ItemStack.EMPTY, true), NONE = new Price(ItemStack.EMPTY, false);
    /** Ground that heals by itself is paid with what digging it up gives, when the exact block is missing. */
    private static final Map<Block, Item> REGROWS = Map.of(Blocks.GRASS_BLOCK, Items.DIRT, Blocks.DIRT_PATH, Items.DIRT, Blocks.FARMLAND, Items.DIRT,
            Blocks.STONE, Items.COBBLESTONE, Blocks.DEEPSLATE, Items.COBBLED_DEEPSLATE);

    private Cost() {}

    public static Price of(BlockState s) {
        if (s.isAir()) return FREE;
        if (s.is(Blocks.WATER)) return s.getFluidState().isSource() ? new Price(new ItemStack(Items.WATER_BUCKET), false) : FREE;
        if (s.is(Terrain.NOT_COPYABLE) || s.getBlock() instanceof LiquidBlock) return NONE;
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) return FREE;
        if (s.hasProperty(BlockStateProperties.BED_PART) && s.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) return FREE;
        var item = s.getBlock().asItem();
        if (item == Items.AIR) return NONE;
        return new Price(new ItemStack(item, count(s)), false);
    }

    /** The half of a door, a bed or a tall plant that comes with the other one, and is not paid for by itself. */
    static boolean comesAlong(BlockState s) {
        return paired(s) && of(s).free();
    }

    static boolean paired(BlockState s) {
        return s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || s.hasProperty(BlockStateProperties.BED_PART);
    }

    /** Where the half is that comes along with this one, or null. */
    @org.jetbrains.annotations.Nullable
    static net.minecraft.core.BlockPos otherHalf(BlockState s, net.minecraft.core.BlockPos pos) {
        if (!paired(s) || of(s).free()) return null;
        return s.hasProperty(BlockStateProperties.BED_PART) ? pos.relative(s.getValue(BlockStateProperties.HORIZONTAL_FACING)) : pos.above();
    }

    /** Where the other half of it stands, whichever this one is, or null. */
    @org.jetbrains.annotations.Nullable
    static net.minecraft.core.BlockPos twin(BlockState s, net.minecraft.core.BlockPos pos) {
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return pos.above(s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? 1 : -1);
        if (!s.hasProperty(BlockStateProperties.BED_PART)) return null;
        var on = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
        return pos.relative(s.getValue(BlockStateProperties.BED_PART) == net.minecraft.world.level.block.state.properties.BedPart.FOOT ? on : on.getOpposite());
    }

    /** Water is only borrowed: carrying a bucket (or having one in the stock) is enough, rivers refill themselves. */
    public static boolean isBorrowed(ItemStack price) {
        return price.is(Items.WATER_BUCKET);
    }

    public static ItemStack substitute(BlockState s) {
        var i = REGROWS.get(s.getBlock());
        return i != null ? new ItemStack(i) : sprouts(s) ? new ItemStack(Items.BONE_MEAL) : ItemStack.EMPTY;
    }

    /** What a piece of ground gives when it is dug up, and is asked for when it is put. */
    static Item dug(BlockState s) {
        var i = REGROWS.get(s.getBlock());
        return i != null ? i : of(s).item().getItem();
    }

    /** The other way round: what that is once it lies in the ground. */
    static BlockState laid(Item i) {
        return i == Items.COBBLESTONE ? Blocks.STONE.defaultBlockState() : i == Items.COBBLED_DEEPSLATE ? Blocks.DEEPSLATE.defaultBlockState() : Block.byItem(i).defaultBlockState();
    }

    /** Wild grass and common flowers, which bone meal brings out of the ground anywhere. */
    private static boolean sprouts(BlockState s) {
        if (s.is(Blocks.WITHER_ROSE) || s.is(Blocks.TORCHFLOWER) || s.is(Blocks.PITCHER_PLANT)) return false;
        return s.is(Blocks.GRASS) || s.is(Blocks.FERN) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.LARGE_FERN) || s.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS) || s.is(net.minecraft.tags.BlockTags.TALL_FLOWERS);
    }

    /** The other item that pays for the same ground: grass where dirt is asked, stone where cobblestone is. */
    public static Item alsoPays(Item asked) {
        for (var e : REGROWS.entrySet()) if (e.getValue() == asked && e.getKey().asItem() != Items.AIR && (e.getKey() == Blocks.GRASS_BLOCK || asked != Items.DIRT)) return e.getKey().asItem();
        return Items.AIR;
    }

    /** The same block, in water or out of it. */
    static boolean onlyDries(BlockState there, BlockState want) {
        return there != want && there.getBlock() == want.getBlock() && there.hasProperty(BlockStateProperties.WATERLOGGED) && there.cycle(BlockStateProperties.WATERLOGGED) == want;
    }

    /** Two states of the same ground, such as dirt and the grass that spread over it. */
    public static boolean sameGround(BlockState a, BlockState b) {
        return a.getBlock() == b.getBlock() || root(a) == root(b);
    }

    private static Item root(BlockState s) {
        var i = REGROWS.get(s.getBlock());
        return i == null ? s.getBlock().asItem() : i;
    }

    private static int count(BlockState s) {
        if (s.hasProperty(BlockStateProperties.SLAB_TYPE)) return s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE ? 2 : 1;
        for (IntegerProperty p : List.of(BlockStateProperties.LAYERS, BlockStateProperties.CANDLES, BlockStateProperties.PICKLES, BlockStateProperties.EGGS, BlockStateProperties.FLOWER_AMOUNT))
            if (s.hasProperty(p)) return s.getValue(p);
        if (s.getBlock() instanceof MultifaceBlock || s.getBlock() instanceof VineBlock) {
            int faces = 0;
            for (var p : PipeBlock.PROPERTY_BY_DIRECTION.values()) if (s.hasProperty(p) && s.getValue(p)) faces++;
            return Math.max(1, faces);
        }
        return 1;
    }

    /** A copied state without anything the item would not bring: grown crops, honey, charges, books. */
    public static BlockState plain(BlockState s) {
        var b = s.getBlock();
        var fresh = b.defaultBlockState();
        for (var p : s.getProperties()) {
            String n = p.getName();
            boolean reset = n.equals("age") || n.equals("honey_level") || n.equals("level") && !(b instanceof LiquidBlock) || n.equals("charges") || n.equals("bites")
                    || n.equals("has_book") || n.equals("has_record") || n.equals("has_bottle_0") || n.equals("has_bottle_1") || n.equals("has_bottle_2")
                    || n.equals("powered") || n.equals("triggered") || n.equals("extended") || n.equals("stage") || n.equals("moisture") || n.equals("eye")
                    || n.equals("berries") || n.equals("dusted") || n.equals("hatch");
            if (reset) s = reset(s, fresh, p);
        }
        if (b instanceof AbstractCauldronBlock && b != Blocks.CAULDRON) return Blocks.CAULDRON.defaultBlockState();
        return s;
    }

    private static <T extends Comparable<T>> BlockState reset(BlockState s, BlockState fresh, net.minecraft.world.level.block.state.properties.Property<T> p) {
        return s.setValue(p, fresh.getValue(p));
    }
}
