package runo.core;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.function.LongPredicate;

/**
 * Water that comes to a height. Over a hollow it rises as far as the lowest place of the rim, and not one block more; in a lake it goes down, and
 * where the lake has no end a piece of it is walled off.
 */
public final class Tide {
    /** No lake of one stroke is larger than that, nor deeper. */
    private static final int MOST = 200_000, DEEP = 64;
    /** How far from the place pointed at the hollow can be. */
    private static final int NEAR = 16;

    /** Whether water goes away instead of coming; the height that was asked for, and the one it comes to. */
    public final boolean falls;
    public final int asked;
    public int level;
    /** Where it would run out if it rose more, or null. */
    @Nullable public BlockPos gate;
    /** The places that get water, or lose it; those where a wall has to stand; and how it meets the land, at its height. */
    public final LongArrayList places = new LongArrayList(), dam = new LongArrayList();
    public final LongOpenHashSet surface = new LongOpenHashSet();

    private Tide(boolean falls, int asked) {
        this.falls = falls;
        this.asked = level = asked;
    }

    /**
     * @param a    the block pointed at: the water comes to its height, or to {@code more} blocks above it
     * @param side how wide a drawing can be
     * @param wide radius of the piece that is walled off, where the water has no end
     * @param only the stakes, when it has to stay between them
     */
    static Tide of(View v, BlockPos a, int more, int side, int wide, @Nullable BoundingBox only) {
        int to = Math.min(a.getY() + more, v.maxY() - 1);
        var from = above(v, a, to);
        if (from != null) return fall(v, from, to, side, wide, only);
        var t = new Tide(false, to);
        var start = more > 0 ? a.above() : beside(v, a);
        if (start != null && passes(v, start, v.get(start))) t.rise(v, a, bottom(v, start), side, only);
        return t;
    }

    /** Water over the block, higher than it should be. */
    @Nullable
    private static BlockPos above(View v, BlockPos a, int to) {
        var p = a.atY(to + 1);
        if (isWet(v.get(p))) return p;
        for (var d : Direction.Plane.HORIZONTAL) if (isWet(v.get(p.relative(d)))) return p.relative(d);
        return null;
    }

    /** The nearest open place at the height of a block, for on a hillside one seldom points at the very edge. */
    @Nullable
    private static BlockPos beside(View v, BlockPos a) {
        int near = Integer.MAX_VALUE;
        BlockPos best = null;
        for (int x = -NEAR; x <= NEAR; x++)
            for (int z = -NEAR; z <= NEAR; z++) {
                int d = x * x + z * z;
                if (d == 0 || d >= near || d > NEAR * NEAR || !v.loaded(a.getX() + x, a.getZ() + z)) continue;
                var p = a.offset(x, 0, z);
                if (!passes(v, p, v.get(p)) || !passes(v, p.above(), v.get(p.above()))) continue;
                near = d;
                best = p;
            }
        return best;
    }

    /** Where it runs to from there: down, and along the ground to the nearest place where it can go down again. */
    private static BlockPos bottom(View v, BlockPos from) {
        while (true) {
            while (from.getY() > v.minY() && !isFull(v.get(from)) && passes(v, from.below(), v.get(from.below()))) from = from.below();
            if (from.getY() <= v.minY() || isFull(v.get(from))) return from;
            var seen = new LongOpenHashSet();
            var queue = new LongArrayFIFOQueue();
            queue.enqueue(from.asLong());
            seen.add(from.asLong());
            BlockPos next = null;
            while (next == null && !queue.isEmpty()) {
                var p = BlockPos.of(queue.dequeueLong());
                for (var d : Direction.Plane.HORIZONTAL) {
                    var q = p.relative(d);
                    if (q.distSqr(from) > NEAR * NEAR || !v.loaded(q.getX(), q.getZ()) || !passes(v, q, v.get(q)) || !seen.add(q.asLong())) continue;
                    if (isFull(v.get(q))) return q;
                    if (passes(v, q.below(), v.get(q.below()))) next = q;
                    queue.enqueue(q.asLong());
                }
            }
            if (next == null) return from;
            from = next;
        }
    }

    private static boolean isWet(BlockState s) {
        return s.getFluidState().is(FluidTags.WATER);
    }

    private static boolean isFull(BlockState s) {
        return isWet(s) && s.getFluidState().isSource();
    }

    /** Where water can be. What it would wash away, such as a torch, is given back like anything that is cut; what has an owner holds it. */
    @SuppressWarnings("deprecation")
    private static boolean passes(View v, BlockPos p, BlockState s) {
        if (s.isAir() || isWet(s)) return true;
        return s.getFluidState().isEmpty() && !s.blocksMotion() && !Terrain.isOwned(v.level, v.there(p), s);
    }

    // ---- rising

    /**
     * The lowest places first. Each time there is nothing left but to go one block higher, everything up to there is known to hold water; so when it runs out
     * of the land that can be drawn on, the height before that one is as far as it goes.
     */
    private void rise(View v, BlockPos a, BlockPos start, int side, @Nullable BoundingBox only) {
        int x0 = only != null ? only.minX() - 1 : a.getX() - side, x1 = only != null ? only.maxX() + 1 : a.getX() + side, z0 = only != null ? only.minZ() - 1 : a.getZ() - side, z1 = only != null ? only.maxZ() + 1 : a.getZ() + side;
        int low = Math.max(v.minY(), asked - DEEP), w = x1 - x0 + 1, d = z1 - z0 + 1, high = asked - low + 1;
        var seen = new java.util.BitSet(w * d * high);
        var at = new IntArrayList[high]; // by height: a place, and where the way to it went ashore; the first that came is the first to go on
        var head = new int[high];
        for (int i = 0; i < high; i++) at[i] = new IntArrayList();
        if (start.getY() < low || start.getY() > asked || start.getX() < x0 || start.getX() > x1 || start.getZ() < z0 || start.getZ() > z1) return;
        int first = ((start.getY() - low) * d + start.getZ() - z0) * w + start.getX() - x0;
        seen.set(first);
        at[start.getY() - low].add(first);
        at[start.getY() - low].add(first);
        int now = 0, top = -1, sure = 0, visited = 0, sx0 = x1, sx1 = x0, sz0 = z1, sz1 = z0;
        while (true) {
            while (now < high && head[now] == at[now].size()) now++;
            if (now >= high) break;
            if (now > top) {
                top = now;
                sure = places.size();
            }
            int i = at[now].getInt(head[now]++), through = at[now].getInt(head[now]++), x = x0 + i % w, z = z0 + i / w % d, y = low + now;
            // It leaves the hollow where it is over land for the first time at this height; what it runs into after that is not the rim any more.
            if (through / w / d < top || afloat(v, seen, through, w * d, new BlockPos(x0 + through % w, low + through / w / d, z0 + through / w % d))) through = i;
            var p = new BlockPos(x, y, z);
            var s = v.get(p);
            boolean full = isFull(s), out = x == x0 || x == x1 || z == z0 || z == z1 || !v.loaded(x, z) || y == low;
            if (!full) {
                sx0 = Math.min(sx0, x);
                sx1 = Math.max(sx1, x);
                sz0 = Math.min(sz0, z);
                sz1 = Math.max(sz1, z);
                out |= sx1 - sx0 >= side || sz1 - sz0 >= side;
            }
            if (out && !full || ++visited > MOST) { // beyond water there is only more water
                gate = new BlockPos(x0 + through % w, low + through / w / d, z0 + through / w % d);
                places.size(sure);
                level = low + top - 1;
                break;
            }
            if (!full) places.add(p.asLong());
            surface.add(p.asLong());
            if (out) continue;
            for (var f : Direction.values()) {
                if (f == Direction.UP && y == asked) continue;
                var q = p.relative(f);
                int n = i + f.getStepX() + f.getStepZ() * w + f.getStepY() * w * d;
                if (seen.get(n)) continue;
                var there = v.get(q);
                // Under water there is water, down to the bottom: no need to look at all of it.
                if (full && f == Direction.DOWN && isFull(there) || !passes(v, q, there)) continue;
                seen.set(n);
                at[q.getY() - low].add(n);
                at[q.getY() - low].add(through);
            }
            if (now > 0 && head[now - 1] < at[now - 1].size()) now--;
        }
        surface.removeIf((long k) -> BlockPos.getY(k) != level);
    }

    private static boolean afloat(View v, java.util.BitSet seen, int i, int layer, BlockPos p) {
        return i >= layer && seen.get(i - layer) || isFull(v.get(p.below()));
    }

    // ---- falling

    private static Tide fall(View v, BlockPos from, int to, int side, int wide, @Nullable BoundingBox only) {
        LongPredicate stakes = only == null ? k -> true : k -> BlockPos.getX(k) >= only.minX() && BlockPos.getX(k) <= only.maxX() && BlockPos.getZ(k) >= only.minZ() && BlockPos.getZ(k) <= only.maxZ();
        var t = new Tide(true, to);
        if (t.sink(v, from, side, stakes) || only != null) return t.shore();
        double r = (wide + 0.5) * (wide + 0.5);
        t = new Tide(true, to);
        t.sink(v, from, 2 * wide + 1, k -> {
            double x = BlockPos.getX(k) - from.getX(), z = BlockPos.getZ(k) - from.getZ();
            return x * x + z * z <= r;
        });
        return t.shore();
    }

    private Tide shore() {
        for (long k : places) if (BlockPos.getY(k) == asked + 1) surface.add(k);
        return this;
    }

    /** Whether the water that is drawn there, or that was there and is drawn away, belongs to a drawing of this rune. */
    static boolean drawn(View v, BlockMap over, long k) {
        var s = over.get(k);
        return s != null && (isWet(s) || isWet(v.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k))));
    }

    /** All the water above the height that hangs together. Where it goes on beyond what is asked for, a wall. False when there is too much of it. */
    private boolean sink(View v, BlockPos from, int side, LongPredicate in) {
        var seen = new LongOpenHashSet();
        var queue = new LongArrayFIFOQueue();
        queue.enqueue(from.asLong());
        seen.add(from.asLong());
        int x0 = from.getX(), x1 = x0, z0 = from.getZ(), z1 = z0;
        while (!queue.isEmpty()) {
            long k = queue.dequeueLong();
            var p = BlockPos.of(k);
            x0 = Math.min(x0, p.getX());
            x1 = Math.max(x1, p.getX());
            z0 = Math.min(z0, p.getZ());
            z1 = Math.max(z1, p.getZ());
            if (x1 - x0 >= side || z1 - z0 >= side || seen.size() > MOST) return false;
            boolean edge = false;
            for (var f : Direction.values()) {
                var q = p.relative(f);
                if (q.getY() <= asked || !isWet(v.get(q))) continue;
                if (!in.test(q.asLong())) edge = true;
                else if (seen.add(q.asLong())) queue.enqueue(q.asLong());
            }
            (edge ? dam : places).add(k);
        }
        return true;
    }

    // ---- what it draws

    public void draw(View v, BlockMap out) {
        for (long k : places) {
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            if (!falls) {
                out.put(k, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), false);
                continue;
            }
            var s = v.get(x, y, z);
            // What is only drawn was never wet. A fence that stands in the water stays, and dries.
            if (!isWet(v.real(x, y, z))) out.put(k, v.real(x, y, z), false);
            else if (s.hasProperty(BlockStateProperties.WATERLOGGED) && !Terrain.isGrowth(s)) out.put(k, s.setValue(BlockStateProperties.WATERLOGGED, false), false);
            else out.put(k, BlockMap.DRY, false);
        }
        for (long k : dam) out.put(k, net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), true);
    }
}
