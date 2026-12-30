package runo.core;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** One material as a whole block, as half of one and as stairs: what a way is made of that is walked up without a jump. */
public record Steps(BlockState whole, BlockState slab, @Nullable BlockState stairs) {
    private static final Map<Block, Optional<Steps>> KNOWN = new ConcurrentHashMap<>();

    /** The three of them, whichever is given. Null for what has no slab. */
    @Nullable
    public static Steps of(BlockState s) {
        return KNOWN.computeIfAbsent(s.getBlock(), Steps::find).orElse(null);
    }

    /** They go by their names, as everybody calls them: oak_planks, oak_slab, oak_stairs; stone_bricks, stone_brick_slab. */
    private static Optional<Steps> find(Block b) {
        var id = BuiltInRegistries.BLOCK.getKey(b);
        String name = id.getPath();
        if (b instanceof SlabBlock) name = cut(name, "_slab");
        else if (b instanceof StairBlock) name = cut(name, "_stairs");
        var roots = new LinkedHashSet<String>();
        roots.add(name);
        for (var end : new String[]{"_planks", "_block", "s"}) roots.add(cut(name, end));
        for (var root : roots) {
            var slab = b instanceof SlabBlock ? b : named(id, root + "_slab");
            if (!(slab instanceof SlabBlock)) continue;
            var stairs = b instanceof StairBlock ? b : named(id, root + "_stairs");
            var half = slab.defaultBlockState();
            var whole = b instanceof SlabBlock ? half.setValue(SlabBlock.TYPE, SlabType.DOUBLE) : b instanceof StairBlock ? under(b) : b.defaultBlockState();
            return Optional.of(new Steps(whole, half, stairs instanceof StairBlock ? stairs.defaultBlockState() : null));
        }
        return Optional.empty();
    }

    /** The whole block that stairs are made of: stone_bricks for stone_brick_stairs. Where nobody can tell, two of their slabs, or cobblestone. */
    static BlockState under(Block stairs) {
        var id = BuiltInRegistries.BLOCK.getKey(stairs);
        String root = cut(id.getPath(), "_stairs");
        for (var end : new String[]{"_planks", "_block", "s", ""}) {
            var whole = named(id, root + end);
            if (whole != null && whole != stairs) return whole.defaultBlockState();
        }
        return named(id, root + "_slab") instanceof SlabBlock slab ? slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE) : net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState();
    }

    private static String cut(String name, String end) {
        return name.endsWith(end) ? name.substring(0, name.length() - end.length()) : name;
    }

    @Nullable
    private static Block named(ResourceLocation id, String path) {
        return BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(id.getNamespace(), path)).orElse(null);
    }

    /** Stairs that rise that way, or the whole block where there are none. */
    public BlockState rising(Direction up) {
        return stairs == null ? whole : stairs.setValue(StairBlock.FACING, up);
    }

    /** How a floor goes over a stretch of columns. */
    public static final class Floor {
        private static final int NOWHERE = Integer.MIN_VALUE;
        /** From how much of a climb on there are stairs where somebody asked for some; and the least there is to tell which way it goes up. */
        private static final double STEEP = 0.25, LEAN = 0.05;
        /** Where the topmost piece of each column is; which way it rises if it is a stair; and whether it is half a block. */
        final int[] at;
        final Direction[] rise;
        final boolean[] half;
        /** How far up the column before it is, on the way up. */
        final int[] before;

        /**
         * Heights are rounded to halves, and where that still leaves a whole block from one column to the next there is a stair.
         *
         * @param high height of the topmost block, {@code on} which columns it goes over, {@code w} columns in a row
         */
        public Floor(double[] high, boolean[] on, int w) {
            this(high, on, w, true, false, null);
        }

        /**
         * @param halves whether it goes in half steps, or only in stairs of a whole block each
         * @param steep  there are stairs wherever it climbs fast, though half steps would do
         * @param way    where the way goes at each column: on a slant that is where the stairs look, all of them the same. Null when nobody knows
         */
        Floor(double[] high, boolean[] on, int w, boolean halves, boolean steep, @Nullable Direction[] way) {
            int n = high.length;
            at = new int[n];
            before = new int[n];
            rise = new Direction[n];
            half = new boolean[n];
            java.util.Arrays.fill(at, NOWHERE);
            var up = new double[n]; // how high the foot gets on each, less than was asked for where a stair begins on half a block
            // From the lowest to the highest, for each one goes by the one before it.
            for (int i : java.util.stream.IntStream.range(0, n).filter(i -> on[i]).boxed().sorted(java.util.Comparator.comparingDouble(i -> high[i])).toList()) {
                double gx = lean(high, on, i, i % w > 0, i % w < w - 1, 1), gz = lean(high, on, i, i >= w, i + w < n, w), h = halves && !(steep && Math.hypot(gx, gz) > STEEP) ? halves(high[i]) : Math.round(high[i]);
                up[i] = h;
                at[i] = before[i] = (int) Math.ceil(h);
                half[i] = h != Math.floor(h);
                boolean first = way != null && way[i] != null ? way[i].getAxis() == Direction.Axis.X : Math.abs(gx) >= Math.abs(gz);
                for (int turn = 0; turn < 2 && rise[i] == null; turn++) {
                    boolean east = first == (turn == 0);
                    if (Math.abs(east ? gx : gz) < LEAN) continue;
                    int step = east ? gx > 0 ? 1 : -1 : gz > 0 ? w : -w, k = i - step;
                    if (k < 0 || k >= n || east && k / w != i / w || !on[k] || at[k] == NOWHERE || h - up[k] < 1) continue;
                    rise[i] = east ? gx > 0 ? Direction.EAST : Direction.WEST : gz > 0 ? Direction.SOUTH : Direction.NORTH;
                    half[i] = false;
                    up[i] = at[i] = (int) Math.floor(h);
                    before[i] = at[k];
                }
            }
        }

        private static double halves(double h) {
            return Math.round(h * 2) / 2.0;
        }

        private static double lean(double[] high, boolean[] on, int i, boolean back, boolean ahead, int step) {
            back &= back && on[i - step];
            ahead &= ahead && on[i + step];
            return ((ahead ? high[i + step] : high[i]) - (back ? high[i - step] : high[i])) / (back && ahead ? 2 : 1);
        }

        public interface Each {
            void at(int column, int ground, BlockState piece);
        }

        /** Every column it goes over: its ground, and what stands on it, or air where the ground itself is walked on. */
        public void each(Each e, Steps of) {
            for (int i = 0; i < at.length; i++) if (at[i] != NOWHERE) e.at(i, ground(i), half[i] ? of.slab : rise[i] != null ? of.rising(rise[i]) : BlockMap.AIR);
        }

        /** The ground of a column: under half a block or a stair it is the block below. */
        int ground(int i) {
            return half[i] || rise[i] != null ? at[i] - 1 : at[i];
        }
    }
}
