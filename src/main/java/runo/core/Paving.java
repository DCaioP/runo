package runo.core;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * What a way is paved with, when it is not of whole blocks alone: each of those that were picked goes where it fits. Whole ones, or else slabs that lie even with
 * the land, where it is level; slabs where it is half a block higher; and stairs, turned the way it goes up, where it climbs a block. What none was picked of
 * comes from the material of the others, and only where there is no way without it.
 *
 * @param level  where one walks and it does not climb, and {@code under} what is beneath that and has to be a whole block
 * @param half   slabs, as they lie half a block higher
 * @param stairs may be none, where nobody makes any of that material: then it is a whole block
 * @param halves whether it goes in half steps at all; and {@code steep}, whether it is stairs that somebody asked for where it climbs faster
 */
record Paving(List<BlockState> level, List<BlockState> under, List<BlockState> half, List<BlockState> stairs, boolean halves, boolean steep) {
    private static boolean slab(BlockState s) {
        return s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) != SlabType.DOUBLE;
    }

    private static boolean stair(BlockState s) {
        return s.getBlock() instanceof StairBlock;
    }

    /**
     * @param of      what was picked, each as many times as it has parts
     * @param stepped it was asked to go in half steps, whatever it is of
     * @param told    each of them has its own stretch of the way, and keeps it
     * @return null when they are whole blocks, and nobody asked for more
     */
    @Nullable
    static Paving of(List<BlockState> of, boolean stepped, boolean told) {
        boolean slabs = of.stream().anyMatch(Paving::slab), stairs = of.stream().anyMatch(Paving::stair);
        if (!slabs && !stairs && (!stepped || of.stream().allMatch(s -> Steps.of(s) == null))) return null;
        Function<BlockState, BlockState> whole = Paving::whole,
                flat = s -> slab(s) ? s.getBlock().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP) : whole.apply(s),
                half = s -> slab(s) ? s.getBlock().defaultBlockState() : Steps.of(s) == null ? null : Steps.of(s).slab(),
                rise = s -> stair(s) ? s.getBlock().defaultBlockState() : Steps.of(s) == null ? null : Steps.of(s).stairs();
        if (told) return new Paving(each(of, flat), each(of, whole), each(of, half), each(of, rise), stepped || slabs, stairs);
        // Stairs are for climbing, and a slab whose whole block was picked too is for half a step: neither is a floor, as long as there is another.
        var floor = of.stream().filter(s -> !stair(s) && !(slab(s) && of.stream().anyMatch(o -> !slab(o) && !stair(o) && Steps.of(o) != null && Steps.of(o).slab().is(s.getBlock())))).toList();
        if (floor.isEmpty()) floor = of;
        var firm = floor.stream().filter(s -> !s.is(Terrain.NATURAL)).toList(); // grass is to be walked on, and no beam
        return new Paving(each(floor, flat), each(firm.isEmpty() ? floor : firm, whole), each(slabs ? of.stream().filter(Paving::slab).toList() : of, half), each(stairs ? of.stream().filter(Paving::stair).toList() : of, rise), stepped || slabs, stairs);
    }

    /** What becomes of each. Whatever there is none of leaves its place to the one that is closest. */
    private static List<BlockState> each(List<BlockState> of, Function<BlockState, BlockState> as) {
        var all = of.stream().map(as).toList();
        var out = new ArrayList<BlockState>();
        for (int i = 0; i < all.size(); i++)
            for (int far = 0; far < all.size() && out.size() <= i; far++)
                for (int k : new int[]{i - far, i + far}) if (out.size() <= i && k >= 0 && k < all.size() && all.get(k) != null) out.add(all.get(k));
        return out;
    }

    /** The lower half of a gap in a floor that hangs: it closes what is under the slab above it. */
    static BlockState hung(BlockState slab) {
        return slab.setValue(SlabBlock.TYPE, SlabType.TOP);
    }

    /** A block with nothing missing, of whatever that one is. */
    static BlockState whole(BlockState s) {
        return slab(s) ? s.setValue(SlabBlock.TYPE, SlabType.DOUBLE) : stair(s) ? Steps.under(s.getBlock()) : s;
    }

    /** What somebody put into a mold as a piece of its floor, where the floor is half a block higher or climbs: null where there is nothing there. */
    @Nullable
    static BlockState painted(BlockState s, boolean half, @Nullable Direction rise) {
        if (!slab(s)) return s;
        boolean even = s.getValue(SlabBlock.TYPE) == SlabType.TOP;
        if (rise != null) return even && Steps.of(s) != null ? Steps.of(s).rising(rise) : s;
        return !half ? s : even ? s.setValue(SlabBlock.TYPE, SlabType.BOTTOM) : null;
    }

    static boolean piece(BlockState s) {
        return slab(s) || stair(s);
    }
}
