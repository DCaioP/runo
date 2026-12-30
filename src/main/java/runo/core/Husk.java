package runo.core;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/**
 * What is raised with nothing inside: only what lies near the air is put, and the rest is neither put nor paid for. It is never dug: what was there before
 * stays, and what is raised stands on it.
 *
 * <p>The inside is kept in the drawing as {@link BlockMap#HOLLOW}, and whoever draws over it finds a hill that is whole. So a stroke that opens it has only
 * to close it again, as deep as the skin goes, and that is done here, after each of them, whatever it was.
 */
public final class Husk {
    /** How many steps, from block to block across their sides, it is from the open to what is left empty. One block of the skin can be dug anywhere, and there is another one behind it. */
    public static final int THICK = 2;
    /** How many times as many places as blocks a drawing may have, with those that are left empty. */
    public static final int MOST = 4;
    /** Every place that is so near, the nearest ones first. */
    private static final int[][] NEAR = near();
    /** The first of them, that touch it. */
    private static final int BESIDE = 6;

    private Husk() {}

    private static int[][] near() {
        var all = new java.util.ArrayList<int[]>();
        for (int far = 1; far <= THICK; far++)
            for (int y = -far; y <= far; y++)
                for (int z = -far; z <= far; z++)
                    for (int x = -far; x <= far; x++) if (Math.abs(x) + Math.abs(y) + Math.abs(z) == far) all.add(new int[]{x, y, z});
        return all.toArray(int[][]::new);
    }

    /** Whether it comes down when there is nothing under it. */
    public static boolean falls(BlockState s) {
        return s.getBlock() instanceof Fallable;
    }

    private static final Map<Block, Block> FIRM = Map.of(Blocks.SAND, Blocks.SANDSTONE, Blocks.SUSPICIOUS_SAND, Blocks.SANDSTONE, Blocks.RED_SAND, Blocks.RED_SANDSTONE);

    /** The same, or what is most like it and stays where it is put. */
    static BlockState firm(BlockState s) {
        if (!falls(s)) return s;
        var as = FIRM.get(s.getBlock());
        if (as != null) return as.defaultBlockState();
        var id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        if (id.getPath().endsWith("_concrete_powder")) {
            var set = BuiltInRegistries.BLOCK.get(new ResourceLocation(id.getNamespace(), id.getPath().replace("_powder", "")));
            if (set != Blocks.AIR && !falls(set.defaultBlockState())) return set.defaultBlockState();
        }
        return Blocks.STONE.defaultBlockState();
    }

    /** What would be there if it had been filled: as under the skin that is over it. */
    private static BlockState core(View v, int x, int y, int z) {
        int up = 1;
        while (y + up <= v.maxY() && v.isHollow(x, y + up, z)) up++;
        var s = Terrain.under(Terrain.clean(v.get(x, y + up, z)));
        if (!Terrain.isGround(s) || !s.canOcclude() || s.hasBlockEntity() || s.is(Blocks.DIRT) && up > 2) return Blocks.STONE.defaultBlockState();
        return firm(s);
    }

    /**
     * After a stroke, on all the sides of a mirror: leaves out the inside of what it raises, and closes what it opened of others that are hollow.
     *
     * @param out    what the stroke puts and takes away, whole
     * @param hollow whether it raises with nothing inside
     * @param erase  whether it gives back what was there before the drawing
     */
    static void fit(View v, BlockMap out, boolean hollow, boolean erase) {
        if (out.isEmpty() || !hollow && !v.isHollowed()) return;
        if (erase) {
            for (long k : new LongArrayList(out.cells.keySet())) if (v.isHollowAhead(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k))) out.put(k, BlockMap.HOLLOW, false);
            mend(v, out);
            return;
        }
        var land = new Land(v, out);
        if (hollow) empty(v, out, land);
        if (v.isHollowed()) close(v, out, land);
    }

    private static void empty(View v, BlockMap out, Land land) {
        var raised = new LongOpenHashSet(out.size()); // as large as it may get: filled in the order of another one while it grows, it would take ten times as long
        for (var e : out.cells.long2ObjectEntrySet()) if (land.raises(e.getLongKey(), e.getValue())) raised.add(e.getLongKey());
        if (raised.isEmpty()) return;
        var all = new LongArrayList(raised);
        var drawn = v.over();
        // What was the skin before, and is under this one now: it was open near what this stroke fills, or else it stays as it is.
        if (drawn != null) for (var e : drawn.cells.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            if (land.has(k) && !out.cells.containsKey(k) && e.getValue() != BlockMap.HOLLOW && land.raises(k, e.getValue()) && touches(raised, k)) all.add(k);
        }
        var inside = new LongOpenHashSet(all.size());
        for (long k : all) if (land.deep(k)) inside.add(k);
        var held = new LongArrayList();
        for (long k : inside) {
            long up = BlockPos.offset(k, 0, 1, 0);
            if (inside.contains(up) || v.isHollow(BlockPos.getX(up), BlockPos.getY(up), BlockPos.getZ(up)) && out.get(up) == null) continue;
            var over = land.state(up);
            if (!falls(over)) continue;
            // Nobody sees what hangs there: it can be of anything that holds. But what the land has over it needs something under it.
            if (raised.contains(up) || drawn != null && drawn.get(up) != null) out.put(up, firm(over), true);
            else held.add(k);
        }
        for (long k : held) {
            var s = land.state(k);
            inside.remove(k);
            if (falls(s)) out.put(k, firm(s), true);
        }
        for (long k : inside) out.put(k, BlockMap.HOLLOW, false);
    }

    private static boolean touches(LongOpenHashSet raised, long k) {
        for (var d : NEAR) if (raised.contains(BlockPos.offset(k, d[0], d[1], d[2]))) return true;
        return false;
    }

    /** The same for what becomes of a drawing when something is taken out of it, or laid in it again: what is empty may come to lie at the open. */
    public static void mend(View v, BlockMap out) {
        if (out.isEmpty() || !out.isHollowed() && !v.isHollowed()) return;
        var land = new Land(v, out);
        for (long k : new LongArrayList(out.cells.keySet()))
            if (out.get(k) == BlockMap.HOLLOW && !land.deep(k)) out.put(k, core(v, BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)), false);
        close(v, out, land);
    }

    /** Where the open comes too near to what is empty, or what falls comes over it, there has to be something. */
    private static void close(View v, BlockMap out, Land land) {
        var cells = new LongArrayList(out.cells.keySet());
        var back = new BlockMap();
        for (long k : cells) {
            var s = out.get(k);
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            if (falls(s)) back(v, out, back, x, y - 1, z, true);
            if (land.closed(k)) continue;
            for (int i = 0; i < NEAR.length; i++) back(v, out, back, x + NEAR[i][0], y + NEAR[i][1], z + NEAR[i][2], i >= BESIDE);
        }
        for (var e : back.cells.long2ObjectEntrySet()) out.put(e.getLongKey(), e.getValue(), back.loose.contains(e.getLongKey()));
    }

    private static void back(View v, BlockMap out, BlockMap back, int x, int y, int z, boolean buried) {
        long k = BlockPos.asLong(x, y, z);
        if (!v.isHollow(x, y, z) || out.cells.containsKey(k)) return;
        var had = back.get(k);
        if (had == null) back.put(k, core(v, x, y, z), buried);
        else if (!buried) back.put(k, had, false);
    }

    /** The land as the stroke leaves it, as nothing but closed or open. Every place is asked for many times, so what is known of it is kept. */
    private static final class Land {
        private static final int ROOM = 2 * THICK, MOST = 1 << 25;
        private static final byte OPEN = 1, CLOSED = 2;
        final View v;
        final BlockMap out;
        final int x0, y0, z0, w, h, d;
        /** Null when it is too large to be kept. */
        final byte[] known;
        final int[] steps = new int[NEAR.length];

        Land(View v, BlockMap out) {
            this.v = v;
            this.out = out;
            var b = java.util.Objects.requireNonNull(out.bounds());
            x0 = b.minX() - ROOM;
            y0 = b.minY() - ROOM;
            z0 = b.minZ() - ROOM;
            w = b.getXSpan() + 2 * ROOM;
            h = b.getYSpan() + 2 * ROOM;
            d = b.getZSpan() + 2 * ROOM;
            known = (long) w * h * d > MOST ? null : new byte[w * h * d];
            for (int i = 0; i < steps.length; i++) steps[i] = (NEAR[i][1] * d + NEAR[i][2]) * w + NEAR[i][0];
        }

        /** Whether it is near enough to what the stroke changes to be changed by it. */
        boolean has(long k) {
            int x = BlockPos.getX(k) - x0, y = BlockPos.getY(k) - y0, z = BlockPos.getZ(k) - z0;
            return x >= THICK && y >= THICK && z >= THICK && x < w - THICK && y < h - THICK && z < d - THICK;
        }

        BlockState state(long k) {
            var s = out.get(k);
            return s != null ? s : v.get(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
        }

        /** Whether nothing can be seen through it. */
        boolean closed(long k) {
            var s = state(k);
            return s == BlockMap.HOLLOW || s.canOcclude() && s.isSolidRender(v.level, BlockPos.of(k));
        }

        /** Whether that is something put where there was none: ground that is only changed for other ground is no part of what is raised. */
        boolean raises(long k, BlockState s) {
            return s != BlockMap.HOLLOW && s.canOcclude() && s.isSolidRender(v.level, BlockPos.of(k)) && !Terrain.isGround(v.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)));
        }

        /** Whether the open is farther from there than the skin goes. */
        boolean deep(long k) {
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k), i = known == null ? 0 : ((y - y0) * d + z - z0) * w + x - x0;
            for (int n = 0; n < NEAR.length; n++) {
                if (known == null) {
                    if (!closed(BlockPos.asLong(x + NEAR[n][0], y + NEAR[n][1], z + NEAR[n][2]))) return false;
                    continue;
                }
                int at = i + steps[n];
                if (known[at] == 0) known[at] = closed(BlockPos.asLong(x + NEAR[n][0], y + NEAR[n][1], z + NEAR[n][2])) ? CLOSED : OPEN;
                if (known[at] == OPEN) return false;
            }
            return true;
        }
    }
}
