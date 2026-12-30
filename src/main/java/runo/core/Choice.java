package runo.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Which blocks can be asked for in the place of others. The leaf shows by it, and the server decides by it again. */
public final class Choice {
    @Nullable private static Set<Item> lines;

    private Choice() {}

    /** Something that stands in the way, that an item pays for, and that nothing is lost by breaking. */
    public static boolean can(BlockState s) {
        return s.blocksMotion() && pays(s);
    }

    static boolean pays(BlockState s) {
        if (s.hasBlockEntity() || s.getDestroySpeed(EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO) < 0) return false;
        var price = Cost.of(s);
        return !price.free() && !price.impossible() && price.item().getItem() instanceof BlockItem i && i.getBlock() == s.getBlock();
    }

    /** Doors and tall plants come in pairs, and only take the place of each other. */
    private static boolean paired(BlockState s) {
        return s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || s.hasProperty(BlockStateProperties.BED_PART);
    }

    public static boolean fits(BlockState to, BlockState from) {
        return can(to) && paired(to) == paired(from);
    }

    /** The same for what goes along with its family: a button is in nobody's way, but another button may take its place. */
    public static boolean follows(BlockState to, BlockState from) {
        return pays(to) && paired(to) == paired(from) && (to.blocksMotion() || !from.blocksMotion());
    }

    /** The new block, turned the way the old one was. Two mods may mean the same by a side of their own each: then it goes by what they call it. */
    public static BlockState dress(BlockState to, BlockState from) {
        for (var p : from.getProperties()) to = to.hasProperty(p) ? copy(to, from, p) : named(to, to.getBlock().getStateDefinition().getProperty(p.getName()), from, p);
        return to.hasProperty(BlockStateProperties.PERSISTENT) ? to.setValue(BlockStateProperties.PERSISTENT, true) : to; // or the leaves would fall
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState to, BlockState from, Property<T> p) {
        return to.setValue(p, from.getValue(p));
    }

    private static <T extends Comparable<T>, U extends Comparable<U>> BlockState named(BlockState to, @Nullable Property<T> as, BlockState from, Property<U> p) {
        return as == null ? to : as.getValue(p.getName(from.getValue(p))).map(v -> to.setValue(as, v)).orElse(to);
    }

    /** Every one there is, in the order of the game. */
    public static List<Block> all() {
        var all = new ArrayList<Block>();
        for (var i : BuiltInRegistries.ITEM) if (i instanceof BlockItem b && can(b.getBlock().defaultBlockState())) all.add(b.getBlock());
        return all;
    }

    /** The lines of the bill they can be on: what pays for each. */
    public static Set<Item> lines() {
        if (lines == null) {
            lines = new LinkedHashSet<>();
            for (var b : all()) lines.add(Bill.line(b.defaultBlockState()));
            for (var i : BuiltInRegistries.ITEM) if (i instanceof BlockItem b && b.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock) lines.add(i);
        }
        return lines;
    }
}
