package runo.core;

import java.util.ArrayDeque;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.jetbrains.annotations.Nullable;

/** All of a building, or all of a tree, found from one of its blocks: what touches it and is not the land it stands on. */
public final class Whole {
    /** More than this is a town. */
    private static final int MOST = 60_000;

    private Whole() {}

    /** Whether that block is of something that somebody built, or of a tree. */
    public static boolean is(BlockState s) {
        if (s.isAir() || s.getBlock() instanceof LiquidBlock || s.is(Terrain.NATURAL)) return false;
        return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || !Terrain.isGrowth(s);
    }

    /** The space it takes, or null when that block is only land. It is looked for up to {@code far} blocks to each side. */
    @Nullable
    public static BoundingBox of(View v, BlockPos at, int far) {
        if (!is(v.get(at))) return null;
        var from = trunk(v, at);
        var seen = new LongOpenHashSet();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(from);
        seen.add(from.asLong());
        int x0 = at.getX(), y0 = at.getY(), z0 = at.getZ(), x1 = x0, y1 = y0, z1 = z0;
        while (!queue.isEmpty() && seen.size() < MOST) {
            var p = queue.poll();
            var s = v.get(p);
            x0 = Math.min(x0, p.getX());
            y0 = Math.min(y0, p.getY());
            z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX());
            y1 = Math.max(y1, p.getY());
            z1 = Math.max(z1, p.getZ());
            for (var q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                if (Math.abs(q.getX() - at.getX()) > far || Math.abs(q.getZ() - at.getZ()) > far || q.getY() < v.minY() || q.getY() >= v.maxY() || seen.contains(q.asLong()) || !v.loaded(q.getX(), q.getZ())) continue;
                if (!goes(s, v.get(q), q.distManhattan(p) == 1)) continue;
                seen.add(q.asLong());
                queue.add(q.immutable());
            }
        }
        return new BoundingBox(x0, y0, z0, x1, y1, z1);
    }

    /** Leaves that grew know how far their log is. They belong to it, so a tree does not take the one beside it along, nor a house the branches over its roof. */
    private static boolean goes(BlockState from, BlockState to, boolean beside) {
        if (!is(to)) return false;
        if (steps(to) > 0) return beside && steps(to) == steps(from) + 1 && (steps(from) > 0 || from.is(BlockTags.LOGS));
        return steps(from) == 0;
    }

    /** 0 for anything but a leaf that grew. */
    private static int steps(BlockState s) {
        return s.is(BlockTags.LEAVES) && s.hasProperty(LeavesBlock.DISTANCE) && !s.getValue(LeavesBlock.PERSISTENT) ? s.getValue(LeavesBlock.DISTANCE) : 0;
    }

    /** From a leaf that grew, the log it hangs from. */
    private static BlockPos trunk(View v, BlockPos at) {
        var p = at;
        for (int left = steps(v.get(at)); left > 0; left--) {
            BlockPos next = null;
            for (var d : Direction.values()) {
                var s = v.get(p.relative(d));
                if (left == 1 ? s.is(BlockTags.LOGS) : steps(s) == left - 1) next = p.relative(d);
            }
            if (next == null) return p;
            p = next;
        }
        return p;
    }
}
