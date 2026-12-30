package runo.core;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.BitSet;
import java.util.List;

/**
 * Water that comes to a height: the whole of a {@link Lake} goes up or down, or a dry hollow is filled. It rises as far as the lowest place of the rim, and not one
 * block more, unless a wall is asked for there; and where the lake goes on into more water than one drawing holds, a fence keeps it apart from that.
 */
public final class Tide {
    /** Ways of the rune: up to the brim, or with a wall wherever the brim is too low. */
    public static final int BRIM = 0, WALL = 1;
    /** How far below its face a lake is looked at, or a hollow under where the water came from. */
    private static final int DEEP = 64;
    /** How far from the place pointed at the water can be; and how much of a hollow lies under what still is its floor. */
    private static final int NEAR = 16, FLOOR = 2;
    /** How high a hollow is filled by itself, when its floor is pointed at. */
    private static final int FULL = 32;

    /** Whether water goes away instead of coming; the height that was asked for, and the one it comes to. */
    public final boolean falls;
    public final int asked;
    public int level;
    /** The lake it is about, as it is now, or null for a dry hollow; and the height that one begins from: of its face, or of the block that was pointed at. */
    @Nullable public Lake lake;
    public int base;
    /** Whether the floor of a hollow was pointed at: then it begins from its brim. */
    public boolean floor;
    /** Where it would run out if it rose more, or null. */
    @Nullable public BlockPos gate;
    /** A wall that was asked for would be too long; there is more water than a drawing holds. */
    public boolean far, much;
    /** The places that get water, or lose it; those where a fence or a wall has to stand; and how it meets the land, at its height. */
    public final LongArrayList places = new LongArrayList(), dam = new LongArrayList();
    public LongOpenHashSet surface = new LongOpenHashSet();
    /** What was drawn there before, and is not a part of it any more. */
    private final LongArrayList over = new LongArrayList();
    /** Fences, stairs and the like that stand in the water from now on. */
    private final LongArrayList soaked = new LongArrayList();

    private Tide(boolean falls, int asked) {
        this.falls = falls;
        this.asked = level = asked;
    }

    /** All of it at once. */
    static Tide of(View v, Op op, int side) {
        var b = new Basin(v, op.a(), side, Math.max(1, op.radius()), op.usesSelection() ? op.selection() : null, op.path());
        return b.at(op.alt() ? -op.amount() : op.amount(), op.mode() == WALL, Long.MAX_VALUE);
    }

    /** How many blocks it changes. */
    public int size() {
        return places.size() + dam.size() + soaked.size();
    }

    // ---- what was drawn by this rune before

    /** Whether the water that is drawn there, or that was there and is drawn away, belongs to a drawing of this rune. */
    static boolean drawn(View v, BlockMap over, long k) {
        var s = over.get(k);
        return s != null && (Lake.isWet(s) || Lake.isWet(v.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k))));
    }

    /** The same of the fence or the wall that came with it. */
    private static boolean fenced(View v, BlockMap over, long k) {
        return over.loose.contains(k) && over.get(k) == FENCE && Terrain.isOpen(v.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)));
    }

    /**
     * All of that which hangs together with those: half a lake would run into the other half, and a fence is of no use without its water.
     *
     * @param only whether the bed of a river stays, that somebody dug and that has water in it now
     */
    static void whole(View v, BlockMap over, LongOpenHashSet all, boolean only) {
        whole(v, over, all, only, new LongArrayList(all), Long.MAX_VALUE);
    }

    private static boolean whole(View v, BlockMap over, LongOpenHashSet all, boolean only, LongArrayList next, long until) {
        for (int seen = 1; !next.isEmpty(); seen++) {
            if ((seen & 255) == 0 && System.nanoTime() > until) return false;
            long k = next.removeLong(next.size() - 1);
            boolean wall = fenced(v, over, k);
            for (var d : Direction.values()) {
                long n = BlockPos.offset(k, d);
                if ((wall ? fenced(v, over, n) : (only ? poured(v, over, BlockPos.of(n)) : drawn(v, over, n)) || fenced(v, over, n)) && all.add(n)) next.add(n);
            }
            if (wall) for (int i = 0; i < 4; i++) { // it runs on from corner to corner
                long n = BlockPos.offset(k, i < 2 ? 1 : -1, 0, i % 2 == 0 ? 1 : -1);
                if (fenced(v, over, n) && all.add(n)) next.add(n);
            }
        }
        return true;
    }

    /** Water that was poured where there was room for it, or taken from where there was some: not the bed of a river, which was dug first. */
    private static boolean poured(View v, BlockMap over, BlockPos p) {
        var s = over.get(p.asLong());
        if (s == null) return false;
        var was = v.real(p.getX(), p.getY(), p.getZ());
        return Lake.isWet(s) ? !Terrain.isGround(was) : Lake.isWet(was) && (s.isAir() || Cost.onlyDries(was, s));
    }

    // ---- what is pointed at

    /**
     * What was pointed at, looked at once: which water, or which hollow. After that the water can be asked to come to one height after another, and only what is new in
     * each is worked out, a little at a time for whoever cannot wait.
     */
    public static final class Basin {
        public final BlockPos at;
        private final int side, wide;
        @Nullable private final BoundingBox only;
        private final List<BlockPos> lines;
        /** The land, and the land without what this rune drew here before: that is drawn anew, to another height. */
        private final View land;
        private View v;
        private final LongOpenHashSet before = new LongOpenHashSet();
        /** The lake as it is seen, and what it is without that drawing. */
        @Nullable private Lake lake, bed;
        /** The face that is pointed at; and what of the drawing hangs together with it, as far as it was followed. */
        @Nullable private BlockPos face;
        @Nullable private LongArrayList next;
        /** How far it was looked at: nothing yet, what was drawn, the lakes, and all of it. */
        private int step;
        /** Where water comes to rest first in a hollow. */
        @Nullable private BlockPos start;
        private int base;
        private boolean floor, based;
        @Nullable private Rise rise;
        @Nullable private Sink sink;
        /** What came out the last time, and for what: with a mirror it is asked for again until the other sides are known as well. */
        @Nullable private Tide made;
        private int madeBy;
        private boolean madeWalls;
        /** The last one with a wall, for it is another wall at each height. */
        @Nullable private Walled walled;

        public Basin(View land, BlockPos at, int side, int wide, @Nullable BoundingBox only, List<BlockPos> lines) {
            this.at = at;
            this.side = side;
            this.wide = wide;
            this.only = only;
            this.lines = lines;
            this.land = v = land;
        }

        /** Looks at what is there, until that time; true when it is all known. */
        private boolean look(long until) {
            if (step == 0) {
                var w = face = water(land, at);
                base = w != null && Lake.isWet(land.get(at)) ? w.getY() : at.getY();
                based = true;
                var over = land.over();
                if (over != null && !over.isEmpty()) for (var p : w == null ? new BlockPos[]{at.above()} : new BlockPos[]{w, w.above(), at.above()}) if (poured(land, over, p)) before.add(p.asLong());
                if (!before.isEmpty()) next = new LongArrayList(before);
                else if (w == null) hollow();
                else bed = lake = new Lake(land, w, side, wide, only, lines, null);
                step = before.isEmpty() ? 2 : 1;
            }
            if (step == 1) {
                if (!whole(land, land.over(), before, true, next, until)) return false;
                next = null;
                drawn(land.over());
                step = 2;
            }
            if (step == 2) {
                if (bed != null && !bed.run(until) || lake != null && !lake.run(until)) return false;
                step = 3;
            }
            return true;
        }

        private void drawn(BlockMap over) {
            var w = face;
            v = land.without(before);
            // As it was before it was drawn: there may have been water under this one, or over it, or none.
            var fence = new LongOpenHashSet();
            var from = w == null ? at.above() : w;
            while (from.getY() > v.minY() && !Lake.isWet(v.get(from)) && Lake.passes(v, from.below(), v.get(from.below()))) from = from.below();
            if (Lake.isWet(v.get(from))) {
                from = Lake.top(v, from);
                for (long k : before) if (over.get(k) == FENCE && over.loose.contains(k)) fence.add(BlockPos.asLong(BlockPos.getX(k), from.getY(), BlockPos.getZ(k)));
                bed = new Lake(v, from, side, wide, only, lines, fence);
            } else start = bottom(v, from);
            lake = w == null ? bed : new Lake(land, w, side, wide, only, List.of(), fence);
        }

        private void hollow() {
            start = beside(v, at);
            if (start == null && Lake.passes(v, at.above(), v.get(at.above()))) start = at.above();
            if (start == null) return;
            start = bottom(v, start);
            floor = at.getY() - start.getY() < FLOOR;
            based = !floor;
        }

        /** Whether the same water would be found from there: then there is nothing to look for again. Only a round piece is another one from every place. */
        public boolean same(BlockPos p) {
            return p.equals(at) || step == 3 && lake != null && lake.end != Lake.End.ROUND && p.getY() == lake.level && lake.has(p.getX(), p.getZ()) && Lake.isWet(land.get(at));
        }

        /**
         * The water so many blocks higher than what was pointed at, or lower, below zero. Null when it is not worked out yet at that time, by
         * {@link System#nanoTime()}: then to ask again goes on with it.
         */
        @Nullable
        public Tide at(int by, boolean walls, long until) {
            if (made != null && madeBy == by && madeWalls == walls) return made;
            if (!look(until)) return null;
            if (!based) { // the floor: it begins from the brim
                if (!rise().run(at.getY() + FULL, until)) return null;
                base = rise.most(at.getY() + FULL);
                based = true;
            }
            int to = Mth.clamp(base + by, v.minY(), v.maxY() - 1);
            Tide t;
            if (bed != null && to < bed.level) {
                if (sink == null) sink = new Sink(v, bed, side);
                if (!sink.run(to, until)) return null;
                t = sink.tide(to);
            } else if (bed != null && to == bed.level) {
                t = new Tide(before.isEmpty() ? by < 0 : lake != null && to < lake.level, to);
                t.surface = bed.face;
            } else if (bed == null && start == null) {
                t = new Tide(false, to);
                t.level = to - 1;
            } else {
                if (!rise().run(to, until)) return null;
                t = rise.tide(to);
                if (walls && t.gate != null && !t.surface.isEmpty()) {
                    if (walled == null || walled.to != to) walled = new Walled(this, rise, to);
                    if (!walled.run(until)) return null;
                    t = walled.tide(t);
                }
            }
            t.lake = lake;
            t.base = base;
            t.floor = floor;
            if (!before.isEmpty()) {
                var now = new LongOpenHashSet(t.places);
                now.addAll(t.dam);
                now.addAll(t.soaked);
                for (long k : before) if (!now.contains(k)) t.over.add(k);
            }
            made = t;
            madeBy = by;
            madeWalls = walls;
            return t;
        }

        private Rise rise() {
            if (rise == null) rise = new Rise(v, bed, bed == null ? start : at.atY(bed.level), side, only);
            return rise;
        }
    }

    /** The face of the water that is pointed at, or that is close by at the foot of that bank; or null, when it is dry all around. */
    @Nullable
    private static BlockPos water(View v, BlockPos a) {
        if (Lake.isWet(v.get(a))) return Lake.top(v, a);
        var p = a.above();
        if (Lake.isWet(v.get(p))) return Lake.top(v, p);
        for (var d : Direction.Plane.HORIZONTAL) if (Lake.isWet(v.get(p.relative(d)))) return Lake.top(v, p.relative(d));
        var from = beside(v, a);
        if (from == null) return null;
        from = bottom(v, from);
        return Lake.isWet(v.get(from)) ? Lake.top(v, from) : null;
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
                if (!Lake.passes(v, p, v.get(p)) || !Lake.passes(v, p.above(), v.get(p.above()))) continue;
                near = d;
                best = p;
            }
        return best;
    }

    /** Where it runs to from there: down, and along the ground to the nearest place where it can go down again. */
    private static BlockPos bottom(View v, BlockPos from) {
        while (true) {
            while (from.getY() > v.minY() && !isFull(v.get(from)) && Lake.passes(v, from.below(), v.get(from.below()))) from = from.below();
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
                    if (q.distSqr(from) > NEAR * NEAR || !v.loaded(q.getX(), q.getZ()) || !Lake.passes(v, q, v.get(q)) || !seen.add(q.asLong())) continue;
                    if (isFull(v.get(q))) return q;
                    if (Lake.passes(v, q.below(), v.get(q.below()))) next = q;
                    queue.enqueue(q.asLong());
                }
            }
            if (next == null) return from;
            from = next;
        }
    }

    private static boolean isFull(BlockState s) {
        return Lake.isWet(s) && s.getFluidState().isSource();
    }

    /** No more water than that in one drawing: about as much as the largest book holds, for one that is as wide as this. */
    private static int limit(int side) {
        return Mth.clamp(side * side * 16, 4096, 200_000);
    }

    private static boolean beyond(@Nullable BoundingBox only, int x, int z) {
        return only != null && (x < only.minX() || x > only.maxX() || z < only.minZ() || z > only.maxZ());
    }

    // ---- rising

    /**
     * The lowest places first. Each time there is nothing left but to go one block higher, everything up to there is known to hold water; so when it runs out
     * of the land that can be drawn on, the height before that one is as far as it goes. What was found for one height holds for all that are lower.
     */
    private static final class Rise {
        private static final int HIGH = DEEP + FULL + 2 * Op.MAX_AMOUNT;
        private final View v;
        @Nullable private final Lake lake;
        private final int side, x0, z0, w, low;
        @Nullable private final BoundingBox only;
        /** Columns that nothing goes through. */
        final BitSet shut = new BitSet();
        /** By height: a place, and where the way to it went ashore; the first that came is the first to go on. How many places there were when it came to that height. */
        private final IntArrayList[] at = new IntArrayList[HIGH];
        private final BitSet[] seen = new BitSet[HIGH];
        private final int[] head = new int[HIGH], sure = new int[HIGH];
        private final LongArrayList places = new LongArrayList();
        private final LongOpenHashSet dry = new LongOpenHashSet();
        private int now, top = -1, sx0, sx1, sz0, sz1;
        @Nullable private BlockPos gate;
        private boolean over, much;

        Rise(View v, @Nullable Lake lake, BlockPos start, int side, @Nullable BoundingBox only) {
            this.only = only;
            this.v = v;
            this.lake = lake;
            this.side = side;
            w = 2 * side + 1;
            x0 = start.getX() - side;
            z0 = start.getZ() - side;
            low = Math.max(v.minY(), start.getY() - DEEP);
            if (lake == null) {
                sx0 = sx1 = start.getX();
                sz0 = sz1 = start.getZ();
                int i = (start.getZ() - z0) * w + start.getX() - x0;
                add(start.getY() - low, i, i + (start.getY() - low) * w * w);
                return;
            }
            sx0 = lake.x0;
            sx1 = lake.x1;
            sz0 = lake.z0;
            sz1 = lake.z1;
            for (long k : lake.fence) shut.set((BlockPos.getZ(k) - z0) * w + BlockPos.getX(k) - x0);
            int h = lake.level - low;
            for (long k : lake.face) {
                int i = (BlockPos.getZ(k) - z0) * w + BlockPos.getX(k) - x0;
                add(h, i, i + h * w * w);
            }
        }

        private void add(int h, int i, int through) {
            if (at[h] == null) {
                at[h] = new IntArrayList();
                seen[h] = new BitSet(w * w);
            }
            seen[h].set(i);
            at[h].add(i);
            at[h].add(through);
        }

        /** Whether it is known by then how water stands at that height. */
        boolean run(int asked, long until) {
            int last = Math.min(asked - low, HIGH - 1);
            for (int n = 1; !over; n++) {
                while (now <= last && (at[now] == null || head[now] == at[now].size())) now++;
                if (now > last) return true;
                if ((n & 255) == 0 && System.nanoTime() > until) return false;
                if (now > top) {
                    for (int h = top + 1; h <= now; h++) sure[h] = places.size();
                    top = now;
                }
                int i = at[now].getInt(head[now]++), through = at[now].getInt(head[now]++), x = x0 + i % w, z = z0 + i / w, y = low + now;
                // It leaves the hollow where it is over land for the first time at this height; what it runs into after that is not the rim any more.
                if (through / (w * w) < top || afloat(through)) through = i + now * w * w;
                var p = new BlockPos(x, y, z);
                boolean full = isFull(v.get(p)), mine = lake != null && y == lake.level && lake.has(x, z), out = x == x0 || x == x0 + w - 1 || z == z0 || z == z0 + w - 1 || !v.loaded(x, z) || now == 0 || now == HIGH - 1;
                if (!mine) {
                    sx0 = Math.min(sx0, x);
                    sx1 = Math.max(sx1, x);
                    sz0 = Math.min(sz0, z);
                    sz1 = Math.max(sz1, z);
                    out |= beyond(only, x, z) || sx1 - sx0 >= side || sz1 - sz0 >= side || full && lake != null && lake.goesOn(); // over the rim, and into what it is kept apart from
                }
                much = !out && places.size() >= limit(side);
                if (out || much) {
                    if (out) gate = spot(through);
                    over = true;
                    break;
                }
                if (!full) places.add(p.asLong());
                for (var f : Direction.values()) {
                    int h = now + f.getStepY(), j = i + f.getStepX() + f.getStepZ() * w;
                    if (shut.get(j) || seen[h] != null && seen[h].get(j)) continue;
                    var q = p.relative(f);
                    var there = v.get(q);
                    // Under water there is water, down to the bottom: no need to look at all of it.
                    if (full && f == Direction.DOWN && isFull(there)) continue;
                    if (!Lake.passes(v, q, there)) {
                        if (soaks(there) && !Terrain.isOwned(v.level, v.there(q), there)) dry.add(q.asLong());
                        continue;
                    }
                    add(h, j, through);
                }
                if (now > 0 && at[now - 1] != null && head[now - 1] < at[now - 1].size()) now--;
            }
            return true;
        }

        private BlockPos spot(int i) {
            return new BlockPos(x0 + i % (w * w) % w, low + i / (w * w), z0 + i % (w * w) / w);
        }

        private boolean afloat(int i) {
            int h = i / (w * w) - 1;
            return h >= 0 && seen[h] != null && seen[h].get(i % (w * w)) || isFull(v.get(spot(i).below()));
        }

        /** The height it comes to when that one is asked for. */
        int most(int asked) {
            return over ? Math.min(asked, low + top - 1) : asked;
        }

        LongOpenHashSet surface(int y) {
            var all = new LongOpenHashSet();
            int h = y - low;
            if (h >= 0 && h < HIGH && at[h] != null) for (int k = 0; k < at[h].size(); k += 2) all.add(BlockPos.asLong(x0 + at[h].getInt(k) % w, y, z0 + at[h].getInt(k) / w));
            return all;
        }

        Tide tide(int asked) {
            var t = new Tide(false, asked);
            t.level = most(asked);
            int h = t.level - low + 1;
            t.places.addElements(0, places.elements(), 0, h > top ? places.size() : h < 0 ? 0 : sure[h]);
            t.surface = surface(t.level);
            if (t.level < asked) {
                t.gate = gate;
                t.much = much;
            }
            if (lake != null) for (long k : lake.fence) fence(t, BlockPos.getX(k), lake.level + 1, BlockPos.getZ(k));
            soak(t);
            return t;
        }

        /** Closes a column up to the water, wherever it could go through. */
        void fence(Tide t, int x, int from, int z) {
            for (int y = from; y <= t.level; y++) {
                var p = new BlockPos(x, y, z);
                if (Lake.passes(v, p, v.get(p))) t.dam.add(p.asLong());
            }
        }

        /** What can stand in the water as it stands in the air, and has it on every side from now on. */
        private void soak(Tide t) {
            if (dry.isEmpty()) return;
            var wet = new LongOpenHashSet(t.places);
            var all = new LongOpenHashSet();
            for (long k : dry) if (BlockPos.getY(k) <= t.level) all.add(k);
            var next = new LongArrayList(all);
            while (!next.isEmpty() && all.size() < 4096) { // one stands beside the other
                long k = next.removeLong(next.size() - 1);
                for (var d : Direction.values()) {
                    var q = BlockPos.of(BlockPos.offset(k, d));
                    if (q.getY() <= t.level && !all.contains(q.asLong()) && soaks(v.get(q)) && !Terrain.isOwned(v.level, v.there(q), v.get(q)) && all.add(q.asLong())) next.add(q.asLong());
                }
            }
            boolean less = true;
            while (less) less = all.removeIf((long k) -> {
                for (var d : Direction.values()) {
                    if (d == Direction.UP) continue;
                    var q = BlockPos.of(BlockPos.offset(k, d));
                    var s = v.get(q);
                    if (!wet.contains(q.asLong()) && !all.contains(q.asLong()) && !Lake.isWet(s) && Lake.passes(v, q, s)) return true; // it would run out there
                }
                return false;
            });
            t.soaked.addAll(all);
        }
    }

    private static boolean soaks(BlockState s) {
        return s.hasProperty(BlockStateProperties.WATERLOGGED) && !s.getValue(BlockStateProperties.WATERLOGGED) && !Terrain.isGrowth(s);
    }

    // ---- a wall where the rim is too low

    /** Water above the rim: the shortest wall there is, counted in blocks, between what it covers by itself and all the rest. */
    private static final class Walled {
        final int to;
        private final Basin b;
        private final Rise rise;
        private final View v;
        private final int brim, gx, gz, gw;
        private final LongOpenHashSet kept;
        /** What closing each column costs, and how many of them were looked at; what the wall may not run into. */
        private final int[] price;
        private final boolean[] out;
        private int seen;
        @Nullable private Cut cut;
        private final IntArrayList wall = new IntArrayList();
        /** The same water with that wall in its way; none when it would be too long. */
        @Nullable private Rise held;
        private boolean known;

        Walled(Basin b, Rise rise, int to) {
            this.b = b;
            this.to = to;
            this.rise = rise;
            v = b.v;
            brim = rise.most(to);
            kept = rise.surface(brim);
            int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = x0, z1 = x1;
            for (long k : kept) {
                x0 = Math.min(x0, BlockPos.getX(k));
                x1 = Math.max(x1, BlockPos.getX(k));
                z0 = Math.min(z0, BlockPos.getZ(k));
                z1 = Math.max(z1, BlockPos.getZ(k));
            }
            if (b.bed != null) {
                x0 = Math.min(x0, b.bed.x0);
                x1 = Math.max(x1, b.bed.x1);
                z0 = Math.min(z0, b.bed.z0);
                z1 = Math.max(z1, b.bed.z1);
            }
            // All of it has to fit in one drawing: as much room on one side as on the other, and one place more, that is not of it.
            int mx = Math.max(0, b.side - (x1 - x0 + 1)) / 2 + 1, mz = Math.max(0, b.side - (z1 - z0 + 1)) / 2 + 1;
            gx = x0 - mx;
            gz = z0 - mz;
            gw = x1 - x0 + 1 + 2 * mx;
            price = new int[gw * (z1 - z0 + 1 + 2 * mz)];
            out = new boolean[price.length];
        }

        private void look(int i) {
            int x = gx + i % gw, z = gz + i / gw;
            if (i % gw == 0 || i % gw == gw - 1 || i < gw || i >= price.length - gw || !v.loaded(x, z) || beyond(b.only, x, z)) {
                out[i] = true;
                price[i] = Cut.OPEN;
                return;
            }
            if (kept.contains(BlockPos.asLong(x, brim, z)) || rise.shut.get((z - rise.z0) * rise.w + x - rise.x0)) return;
            int y = to;
            for (var p = new BlockPos(x, y, z); y > rise.low && !isFull(v.get(p)) && Lake.passes(v, p, v.get(p)); p = p.below()) y--;
            price[i] = to - y;
            if (y < to && Lake.isWet(v.get(x, y, z))) { // more water, that this is not to run into
                out[i] = true;
                price[i] = Cut.OPEN;
            }
        }

        boolean run(long until) {
            for (; seen < price.length; seen++) {
                if ((seen & 127) == 127 && System.nanoTime() > until) return false;
                look(seen);
            }
            if (cut == null) {
                cut = new Cut(gw, price.clone(), out);
                for (long k : kept) cut.from((BlockPos.getZ(k) - gz) * gw + BlockPos.getX(k) - gx);
            }
            if (!known) {
                int closed = cut.close(b.side * 8, until);
                if (closed < 0) return false;
                known = true;
                if (closed == 0) return true;
                wall.addAll(cut.wall());
                held = new Rise(v, b.bed, b.bed == null ? b.start : b.at.atY(b.bed.level), b.side, b.only);
                for (int i : wall) held.shut.set((gz + i / gw - held.z0) * held.w + gx + i % gw - held.x0);
            }
            return held == null || held.run(to, until);
        }

        /** With the wall; or as it is without one, when that would be too long, or when it does not hold the water after all. */
        Tide tide(Tide without) {
            if (held == null || held.most(to) <= without.level) {
                without.far = held == null;
                return without;
            }
            var t = held.tide(to);
            for (int i : wall) held.fence(t, gx + i % gw, to - price[i] + 1, gz + i / gw);
            return t;
        }
    }

    // ---- falling

    /** The same the other way round, the highest places first: the water that hangs together with the face, and a fence wherever it goes on into what is not of this lake. */
    private static final class Sink {
        private final View v;
        private final Lake lake;
        private final int side, x0, z0, w;
        private final IntArrayList[] at = new IntArrayList[DEEP];
        private final BitSet[] seen = new BitSet[DEEP];
        private final int[] head = new int[DEEP], sure = new int[DEEP + 1], held = new int[DEEP + 1];
        private final LongArrayList places = new LongArrayList(), dam = new LongArrayList();
        private final BitSet mine = new BitSet(), shut = new BitSet();
        private int now, top = -1, sx0, sx1, sz0, sz1;
        private boolean much;

        Sink(View v, Lake lake, int side) {
            this.v = v;
            this.lake = lake;
            this.side = side;
            w = 2 * side + 3;
            sx0 = lake.x0;
            sx1 = lake.x1;
            sz0 = lake.z0;
            sz1 = lake.z1;
            x0 = (sx0 + sx1) / 2 - side - 1;
            z0 = (sz0 + sz1) / 2 - side - 1;
            for (long k : lake.fence) shut.set((BlockPos.getZ(k) - z0) * w + BlockPos.getX(k) - x0);
            for (long k : lake.face) {
                int i = (BlockPos.getZ(k) - z0) * w + BlockPos.getX(k) - x0;
                mine.set(i);
                add(0, i);
            }
        }

        private void add(int h, int i) {
            if (at[h] == null) {
                at[h] = new IntArrayList();
                seen[h] = new BitSet(w * w);
            }
            if (seen[h].get(i)) return;
            seen[h].set(i);
            at[h].add(i);
        }

        boolean run(int asked, long until) {
            int last = Math.min(lake.level - asked, DEEP) - 1;
            for (int n = 1; !much; n++) {
                while (now <= last && (at[now] == null || head[now] == at[now].size())) now++;
                if (now > last) return true;
                if ((n & 255) == 0 && System.nanoTime() > until) return false;
                if (now > top) {
                    for (int h = top + 1; h <= now; h++) {
                        sure[h] = places.size();
                        held[h] = dam.size();
                    }
                    top = now;
                }
                int i = at[now].getInt(head[now]++);
                var p = new BlockPos(x0 + i % w, lake.level - now, z0 + i / w);
                if (shut.get(i)) {
                    dam.add(p.asLong());
                    continue;
                }
                if (much = places.size() >= limit(side)) break;
                boolean edge = false;
                for (var f : Direction.values()) {
                    int h = now - f.getStepY(), j = i + f.getStepX() + f.getStepZ() * w;
                    if (h < 0 || h >= DEEP || seen[h] != null && seen[h].get(j)) continue;
                    var q = p.relative(f);
                    if (!Lake.isWet(v.get(q))) continue;
                    if (mine.get(j) || shut.get(j) || f.getAxis() == Direction.Axis.Y || isUnder(q)) add(h, j);
                    else edge = true;
                }
                (edge ? dam : places).add(p.asLong());
                if (now > 0 && at[now - 1] != null && head[now - 1] < at[now - 1].size()) now--;
            }
            return true;
        }

        /** Whether that is still water of this lake: under a bank of it, or under a bridge that parts its face, and not another one that it runs into below. */
        private boolean isUnder(BlockPos q) {
            int x = q.getX(), z = q.getZ();
            if (!v.loaded(x, z) || Math.max(sx1, x) - Math.min(sx0, x) >= side || Math.max(sz1, z) - Math.min(sz0, z) >= side) return false;
            int y = q.getY();
            while (y < lake.level && Lake.isWet(v.get(x, y + 1, z))) y++;
            if (y == lake.level ? lake.goesOn() : Lake.passes(v, new BlockPos(x, y + 1, z), v.get(x, y + 1, z))) return false;
            sx0 = Math.min(sx0, x);
            sx1 = Math.max(sx1, x);
            sz0 = Math.min(sz0, z);
            sz1 = Math.max(sz1, z);
            return true;
        }

        Tide tide(int asked) {
            var t = new Tide(true, asked);
            int h = Math.min(lake.level - asked, DEEP);
            if (much) h = Math.min(h, top); // the layer where it became too much is not whole
            t.level = lake.level - h;
            t.much = much && t.level > asked;
            t.places.addElements(0, places.elements(), 0, h > top ? places.size() : sure[h]);
            t.dam.addElements(0, dam.elements(), 0, h > top ? dam.size() : held[h]);
            if (h > 0 && at[h - 1] != null) for (int i : at[h - 1]) if (!shut.get(i)) t.surface.add(BlockPos.asLong(x0 + i % w, t.level + 1, z0 + i / w));
            return t;
        }
    }

    // ---- what it draws

    /** What a fence is made of: it may be any earth or rock. */
    static final BlockState FENCE = Blocks.COBBLESTONE.defaultBlockState();

    public void draw(View v, BlockMap out) {
        for (long k : over) out.put(k, v.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)), false);
        for (long k : places) {
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            if (!falls) {
                out.put(k, Blocks.WATER.defaultBlockState(), false);
                continue;
            }
            var s = v.get(x, y, z);
            // What is only drawn was never wet. A fence that stands in the water stays, and dries.
            if (!Lake.isWet(v.real(x, y, z))) out.put(k, v.real(x, y, z), false);
            else if (s.hasProperty(BlockStateProperties.WATERLOGGED) && !Terrain.isGrowth(s)) out.put(k, s.setValue(BlockStateProperties.WATERLOGGED, false), false);
            else out.put(k, BlockMap.DRY, false);
        }
        for (long k : soaked) out.put(k, v.get(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)).setValue(BlockStateProperties.WATERLOGGED, true), false);
        for (long k : dam) out.put(k, FENCE, true);
    }
}
