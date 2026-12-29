package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import runo.Runo;

import java.util.ArrayDeque;
import java.util.HashSet;

/** Tells ground from what grows on it, and finds the surface of a column. */
public final class Terrain {
    public static final TagKey<Block> GROWTH = tag("growth"), NATURAL = tag("natural"), TOPSOIL = tag("topsoil"),
            FILLER = tag("filler"), IMMOVABLE = tag("immovable"), NOT_COPYABLE = tag("not_copyable");
    public static final int NONE = Integer.MIN_VALUE, SCAN = 64;

    private Terrain() {}

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, Runo.id(name));
    }

    /** Plants, trees and loose snow: they go away with the ground that holds them. */
    public static boolean isGrowth(BlockState s) {
        if (s.isAir() || s.getBlock() instanceof LiquidBlock) return false;
        return s.is(GROWTH) || s.getBlock() instanceof BushBlock || s.getBlock() instanceof GrowingPlantBlock || s.canBeReplaced();
    }

    @SuppressWarnings("deprecation")
    public static boolean isGround(BlockState s) {
        return !s.isAir() && !(s.getBlock() instanceof LiquidBlock) && !isGrowth(s) && s.blocksMotion();
    }

    /** Free for a block to be put there: air, water, grass. */
    public static boolean isOpen(BlockState s) {
        return s.isAir() || s.canBeReplaced();
    }

    /** The third law: what has an owner does not move. */
    public static boolean isOwned(Level level, BlockPos pos, BlockState s) {
        return s.hasBlockEntity() || s.is(IMMOVABLE) || !s.isAir() && s.getDestroySpeed(level, pos) < 0;
    }

    /** Height of the ground in a column, looked for around a reference height, so it also works under a roof. */
    public static int surface(View v, int x, int z, int ref) {
        if (!v.loaded(x, z)) return NONE;
        int y = Math.max(v.minY(), Math.min(v.maxY(), ref));
        if (isGround(v.get(x, y, z))) {
            int top = Math.min(v.maxY(), y + SCAN);
            while (y < top && isGround(v.get(x, y + 1, z))) y++;
            return y;
        }
        int bottom = Math.max(v.minY(), y - SCAN);
        while (y > bottom && !isGround(v.get(x, y, z))) y--;
        return isGround(v.get(x, y, z)) ? y : NONE;
    }

    /** What lies under a given surface block. */
    public static BlockState under(BlockState top) {
        if (top.is(TOPSOIL) || top.is(Blocks.FARMLAND)) return Blocks.DIRT.defaultBlockState();
        return top;
    }

    public static BlockState clean(BlockState s) {
        return s.hasProperty(SnowyDirtBlock.SNOWY) ? s.setValue(SnowyDirtBlock.SNOWY, false) : s;
    }

    /** Clears whatever grows on a column: plants on it, or the whole tree standing there. */
    public static void clearGrowth(View v, BlockMap out, int x, int ground, int z) {
        int y = ground + 1;
        if (v.get(x, y, z).is(BlockTags.LOGS)) {
            fell(v, out, x, y, z, false);
            return;
        }
        for (; y <= v.maxY() && y < ground + 32; y++) {
            var s = v.get(x, y, z);
            if (s.isAir() || !isGrowth(s) || s.is(BlockTags.LEAVES)) return;
            out.put(x, y, z, BlockMap.AIR, false);
        }
    }

    /** Empties one place: a tree goes whole. Water stays, for nobody can dig it, unless the place has to be dry. */
    public static void clear(View v, BlockMap out, int x, int y, int z, boolean dry) {
        var s = v.get(x, y, z);
        if (s.is(BlockTags.LOGS)) fell(v, out, x, y, z, false);
        else if (dry && !s.getFluidState().isEmpty()) out.put(x, y, z, BlockMap.DRY, false);
        else if (!s.isAir() && !(s.getBlock() instanceof LiquidBlock)) out.put(x, y, z, BlockMap.AIR, false);
    }

    private static final int MAX_LOGS = 256, MAX_LEAVES = 1024, LEAF_STEPS = 6;

    /** Leaves know how far their log is; one that is closer to another tree stays with it. */
    private static boolean isLeafOf(BlockState s, int steps) {
        return s.is(BlockTags.LEAVES) && (!s.hasProperty(LeavesBlock.DISTANCE) || s.getValue(LeavesBlock.DISTANCE) >= steps || s.getValue(LeavesBlock.PERSISTENT));
    }

    /** The whole tree above that log. {@code grown}: only if it has leaves that nobody put there, for the wall of a cabin is made of logs as well. */
    static void fell(View v, BlockMap out, int x, int y, int z, boolean grown) {
        var logs = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(new BlockPos(x, y, z));
        logs.add(queue.peek());
        while (!queue.isEmpty() && logs.size() < MAX_LOGS) {
            var p = queue.poll();
            for (var q : BlockPos.betweenClosed(p.offset(-1, 0, -1), p.offset(1, 1, 1)))
                if (!logs.contains(q) && v.get(q).is(BlockTags.LOGS)) {
                    var k = q.immutable();
                    logs.add(k);
                    queue.add(k);
                }
        }
        var leaves = new HashSet<BlockPos>();
        var edge = new ArrayDeque<>(logs);
        for (int step = 0; step < LEAF_STEPS; step++) {
            var next = new ArrayDeque<BlockPos>();
            for (var p : edge)
                for (var d : net.minecraft.core.Direction.values()) {
                    var q = p.relative(d);
                    if (leaves.size() < MAX_LEAVES && !logs.contains(q) && !leaves.contains(q) && isLeafOf(v.get(q), step + 1)) {
                        leaves.add(q);
                        next.add(q);
                    }
                }
            edge = next;
        }
        if (grown && leaves.stream().map(v::get).allMatch(s -> s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT))) return;
        logs.forEach(p -> out.put(p.asLong(), BlockMap.AIR, false));
        leaves.forEach(p -> out.put(p.asLong(), BlockMap.AIR, false));
    }
}
