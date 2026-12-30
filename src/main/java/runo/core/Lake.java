package runo.core;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.BitSet;
import java.util.List;

/**
 * The water that is pointed at: all of its face, if there is no more of it than one drawing holds. Where it goes on from there, as a bay does into the sea, a part
 * of it, and where a fence has to stand for that part to be a lake of its own: across the narrows if there are any, along the line that was drawn, or all around.
 */
public final class Lake {
    /** What ends it: the land; or a fence, across the narrows, in a ring, along a line, between the stakes, or where it was drawn the last time. */
    public enum End { SHORE, STRAIT, ROUND, LINE, STAKES, DRAWN }

    /** No fence closes a wider place by itself; and how far the lake reaches at least on this side of it. */
    private static final int NARROW = 24, FAR = 32;
    /** How far a line goes on by itself, to reach the land it was drawn towards. */
    private static final int LEAD = 12;

    /** The height of its face: the topmost block of water. */
    public final int level;
    public End end = End.SHORE;
    /** A line was drawn, but it does not go from shore to shore. */
    public boolean loose;
    /** The blocks of its face, and those of them that are under the fence, which are not of it any more. */
    public final LongOpenHashSet face = new LongOpenHashSet(), fence = new LongOpenHashSet();
    /** From where to where it goes, the fence included. */
    public int x0, x1, z0, z1;

    private final View v;
    private final int side, wx, wz, w;
    private final byte[] known;
    private static final byte WET = 1, OTHER = 2, AWAY = 3;
    /** What the water does not go through. */
    private final BitSet shut = new BitSet();
    private IntArrayList found = new IntArrayList(), far = new IntArrayList();

    // How far the search came: what is tried next to close it.
    private static final int HAD = 0, STAKED = 1, LINED = 2, WHOLE = 3, NARROWS = 4, RING = 5, DONE = 6;
    private int step;
    private final int seed, wide;
    @Nullable private final BoundingBox only;
    private final List<BlockPos> lines;
    @Nullable private final LongOpenHashSet had;
    @Nullable private Walk walk;
    @Nullable private Narrows narrows;

    /**
     * What is asked for; it is found by {@link #run}.
     *
     * @param at    a block of its face
     * @param side  how wide a drawing can be
     * @param wide  radius of the round piece, where there is no other end to it
     * @param only  the stakes, when it has to stay between them
     * @param lines where it was said to end, two points for each line
     * @param had   where the fence stood already, the last time that it was drawn, or null
     */
    Lake(View v, BlockPos at, int side, int wide, @Nullable BoundingBox only, List<BlockPos> lines, @Nullable LongOpenHashSet had) {
        this.v = v;
        this.side = side;
        this.wide = wide;
        this.only = only;
        this.lines = lines;
        this.had = had;
        level = at.getY();
        w = 2 * side + 1;
        wx = at.getX() - side;
        wz = at.getZ() - side;
        known = new byte[w * w];
        seed = index(at.getX(), at.getZ());
    }

    /** Looks for it, until that time by {@link System#nanoTime()}. True once it is found; to ask again goes on with it. */
    boolean run(long until) {
        while (step != DONE) {
            if (System.nanoTime() > until) return false;
            switch (step) {
                case HAD -> {
                    if (had == null || had.isEmpty()) step = STAKED;
                    else {
                        if (walk == null) for (long k : had) if (in(BlockPos.getX(k), BlockPos.getZ(k))) shut.set(index(BlockPos.getX(k), BlockPos.getZ(k)));
                        if (walks(until)) closed(End.DRAWN, STAKED);
                    }
                }
                case STAKED -> {
                    if (only == null) step = LINED;
                    else {
                        rim(i -> x(i) >= only.minX() && x(i) <= only.maxX() && z(i) >= only.minZ() && z(i) <= only.maxZ());
                        keep(End.STAKES);
                    }
                }
                case LINED -> {
                    if (walk == null) for (int i = 0; i + 1 < lines.size(); i += 2) line(lines.get(i), lines.get(i + 1));
                    if (shut.isEmpty()) step = WHOLE;
                    else if (walks(until)) loose = !closed(End.LINE, WHOLE);
                }
                case WHOLE -> {
                    if (walks(until)) closed(End.SHORE, NARROWS);
                }
                case NARROWS -> {
                    if (narrows == null) narrows = new Narrows();
                    int found = narrows.run(until);
                    if (found == 1) keep(End.STRAIT);
                    else if (found == 0) step = RING;
                }
                default -> ring();
            }
        }
        return true;
    }

    /** Goes on with the walk over the water there is; true when it was all seen. */
    private boolean walks(long until) {
        if (walk == null) walk = new Walk();
        return walk.run(until);
    }

    /** Whether the land, and what is shut, close it: then it is that; and otherwise the next thing is tried. */
    private boolean closed(End how, int next) {
        found = walk.found;
        far = walk.far;
        boolean all = !found.isEmpty() && far.isEmpty();
        walk = null;
        if (all) keep(how);
        else {
            shut.clear();
            step = next;
        }
        return all;
    }

    private void ring() {
        double r = Math.min(wide, (side - 1) / 2) + 0.5;
        int cx = x(seed), cz = z(seed);
        rim(i -> (double) (x(i) - cx) * (x(i) - cx) + (double) (z(i) - cz) * (z(i) - cz) <= r * r);
        keep(End.ROUND);
    }

    /** The round piece alone, for while the pointer goes over open water: what else could close it is looked for when it rests. */
    public static Lake round(View v, BlockPos at, int side, int wide) {
        var l = new Lake(v, at, side, wide, null, List.of(), null);
        l.ring();
        return l;
    }

    /** Whether something has to be built for it to be a lake. */
    public boolean goesOn() {
        return end != End.SHORE;
    }

    public boolean has(int x, int z) {
        return face.contains(BlockPos.asLong(x, level, z));
    }

    // ---- the water, looked at only once in each place

    public static boolean isWet(BlockState s) {
        return s.getFluidState().is(FluidTags.WATER);
    }

    private boolean in(int x, int z) {
        return x >= wx && z >= wz && x < wx + w && z < wz + w;
    }

    private int index(int x, int z) {
        return (z - wz) * w + x - wx;
    }

    private int x(int i) {
        return wx + i % w;
    }

    private int z(int i) {
        return wz + i / w;
    }

    private byte kind(int i) {
        if (known[i] == 0) {
            int x = x(i), z = z(i);
            known[i] = !v.loaded(x, z) ? AWAY : isWet(v.get(x, level, z)) && !isWet(v.get(x, level + 1, z)) ? WET : OTHER;
        }
        return known[i];
    }

    /** The place beside that one, or -1 beyond what is looked at. */
    private int beside(int i, int way) {
        return switch (way) {
            case 0 -> i % w == 0 ? -1 : i - 1;
            case 1 -> i % w == w - 1 ? -1 : i + 1;
            case 2 -> i < w ? -1 : i - w;
            default -> i + w < w * w ? i + w : -1;
        };
    }

    private interface Places {
        boolean has(int i);
    }

    // ---- how far it goes

    /** All that hangs together from there, up to what is shut, as wide as one drawing holds; {@link #far} is where it goes on, when there is more of it than that. */
    private final class Walk {
        final IntArrayList found = new IntArrayList(), far = new IntArrayList();
        private final BitSet seen = new BitSet(w * w);
        private int n, ax, bx, az, bz;

        Walk() {
            int from = clear();
            if (from < 0) return;
            found.add(from);
            seen.set(from);
            ax = bx = x(from);
            az = bz = z(from);
        }

        boolean run(long until) {
            for (; n < found.size(); n++) {
                if ((n & 255) == 255 && System.nanoTime() > until) return false;
                int i = found.getInt(n);
                boolean on = false;
                for (int d = 0; d < 4; d++) {
                    int j = beside(i, d);
                    if (j >= 0 && (seen.get(j) || shut.get(j))) continue;
                    if (j < 0 || kind(j) == AWAY) {
                        on = true;
                        continue;
                    }
                    if (known[j] != WET) continue;
                    int x = x(j), z = z(j);
                    if (Math.max(bx, x) - Math.min(ax, x) >= side || Math.max(bz, z) - Math.min(az, z) >= side) {
                        on = true;
                        continue;
                    }
                    ax = Math.min(ax, x);
                    bx = Math.max(bx, x);
                    az = Math.min(az, z);
                    bz = Math.max(bz, z);
                    seen.set(j);
                    found.add(j);
                }
                if (on) far.add(i);
            }
            return true;
        }
    }

    /** The place itself, or, when it is one of those that are shut, the first beside it that is not. */
    private int clear() {
        if (!shut.get(seed)) return seed;
        for (int d = 0; d < 4; d++) {
            int j = beside(seed, d);
            if (j >= 0 && !shut.get(j) && kind(j) == WET) return j;
        }
        return -1;
    }

    /** What is left of it once it is closed, and only as much of the fence as touches it. */
    private void keep(End how) {
        found = new IntArrayList();
        int from = clear();
        x0 = x1 = wx + side;
        z0 = z1 = wz + side;
        var seen = new BitSet(w * w);
        if (from >= 0) {
            found.add(from);
            seen.set(from);
        }
        for (int n = 0; n < found.size(); n++) {
            int i = found.getInt(n);
            face.add(BlockPos.asLong(x(i), level, z(i)));
            reach(i);
            for (int d = 0; d < 4; d++) {
                int j = beside(i, d);
                if (j < 0 || seen.get(j) || kind(j) != WET) continue;
                seen.set(j);
                if (shut.get(j)) {
                    fence.add(BlockPos.asLong(x(j), level, z(j)));
                    reach(j);
                } else found.add(j);
            }
        }
        end = fence.isEmpty() ? End.SHORE : how;
        step = DONE;
        narrows = null;
    }

    private void reach(int i) {
        x0 = Math.min(x0, x(i));
        x1 = Math.max(x1, x(i));
        z0 = Math.min(z0, z(i));
        z1 = Math.max(z1, z(i));
    }

    // ---- what closes it

    /** A fence on the inner edge of some places, wherever the water goes on beyond them. */
    private void rim(Places in) {
        var all = new IntArrayList();
        var seen = new BitSet(w * w);
        all.add(seed);
        seen.set(seed);
        for (int n = 0; n < all.size(); n++) {
            int i = all.getInt(n);
            for (int d = 0; d < 4; d++) {
                int j = beside(i, d);
                boolean out = j < 0 || !in.has(j);
                if (j < 0 || kind(j) == AWAY || out && kind(j) == WET) shut.set(i);
                if (out || seen.get(j) || kind(j) != WET) continue;
                seen.set(j);
                all.add(j);
            }
        }
    }

    /**
     * Whether there are narrows between here and where it goes on. A wall around the one who asks would be short as well: so the place where it is shortest has to
     * stay the same while the ground that is kept on this side of it grows.
     */
    private final class Narrows {
        private final int ax, az, gw;
        private final boolean[] out;
        private final int[] steps;
        private final IntArrayList near = new IntArrayList();
        private final Cut cut;
        @Nullable private IntArrayList last;
        /** How many of the near places are on this side already, and how far from here those are that are to be. */
        private int k, s = 2;

        Narrows() {
            int x0 = x(found.getInt(0)), x1 = x0, z0 = z(found.getInt(0)), z1 = z0;
            for (int i : found) {
                x0 = Math.min(x0, x(i));
                x1 = Math.max(x1, x(i));
                z0 = Math.min(z0, z(i));
                z1 = Math.max(z1, z(i));
            }
            ax = x0;
            az = z0;
            gw = x1 - x0 + 1;
            int gd = z1 - z0 + 1;
            var price = new int[gw * gd];
            out = new boolean[gw * gd];
            for (int i : found) price[(z(i) - az) * gw + x(i) - ax] = 1;
            for (int i : far) out[(z(i) - az) * gw + x(i) - ax] = true;
            steps = new int[gw * gd];
            java.util.Arrays.fill(steps, -1);
            int first = (z(found.getInt(0)) - az) * gw + x(found.getInt(0)) - ax;
            near.add(first);
            steps[first] = 0;
            for (int n = 0; n < near.size(); n++) {
                int i = near.getInt(n);
                if (steps[i] > FAR) break;
                for (int d = 0; d < 4; d++) {
                    int j = d == 0 ? i % gw == 0 ? -1 : i - 1 : d == 1 ? i % gw == gw - 1 ? -1 : i + 1 : d == 2 ? i - gw : i + gw;
                    if (j < 0 || j >= price.length || price[j] == 0 || steps[j] >= 0) continue;
                    steps[j] = steps[i] + 1;
                    near.add(j);
                }
            }
            cut = new Cut(gw, price, out);
        }

        /** 1 when they were found, and are shut from now on; 0 when there are none, and -1 while it is not known. */
        int run(long until) {
            for (; s <= FAR; s *= 2) {
                for (; k < near.size() && steps[near.getInt(k)] <= s; k++) {
                    if (out[near.getInt(k)]) return 0;
                    cut.from(near.getInt(k));
                }
                int closed = cut.close(Math.min(NARROW, side / 2), until);
                if (closed < 1) return closed;
                var wall = cut.wall();
                if (last != null && wall.equals(last)) {
                    for (int i : wall) shut.set(index(ax + i % gw, az + i / gw));
                    return 1;
                }
                last = wall;
            }
            return 0;
        }
    }

    /** From one point to the other, and on from both ends until there is land. */
    private void line(BlockPos a, BlockPos b) {
        int dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), n = Math.max(Math.abs(dx), Math.abs(dz));
        if (n == 0 || n > 2 * side) return;
        for (int i = 0; i <= n; i++) mark(a, dx, dz, n, i);
        for (int i = 1; i <= LEAD && mark(a, dx, dz, n, -i); i++) { }
        for (int i = 1; i <= LEAD && mark(a, dx, dz, n, n + i); i++) { }
    }

    private boolean mark(BlockPos a, int dx, int dz, int n, int i) {
        int x = a.getX() + Math.round((float) dx * i / n), z = a.getZ() + Math.round((float) dz * i / n);
        if (!in(x, z) || kind(index(x, z)) != WET) return false;
        shut.set(index(x, z));
        return true;
    }

    /** The face of the water that this block is in, as far up as it goes. */
    static BlockPos top(View v, BlockPos p) {
        while (p.getY() < v.maxY() && isWet(v.get(p.above()))) p = p.above();
        return p;
    }

    /** Whether water could go there: air, more water, or what it would wash away. What has an owner holds it. */
    @SuppressWarnings("deprecation")
    static boolean passes(View v, BlockPos p, BlockState s) {
        if (s.isAir() || isWet(s)) return true;
        return s.getFluidState().isEmpty() && !s.blocksMotion() && !Terrain.isOwned(v.level, v.there(p), s);
    }
}
