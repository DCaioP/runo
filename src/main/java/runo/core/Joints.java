package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.function.Function;

/** What a block looks like beside its neighbours before any of them is really there: fences hold on to each other, walls rise, stairs turn a corner. */
public final class Joints {
    private Joints() {}

    /** Whether it reaches out for what is beside it, and looks broken where there is a gap. */
    public static boolean holds(BlockState s) {
        return s.getBlock() instanceof FenceBlock || s.getBlock() instanceof WallBlock || s.getBlock() instanceof IronBarsBlock;
    }

    /**
     * Some of a drawing became other blocks: a fence that is a wall now, or stands beside one, looks again for what it can hold on to.
     *
     * @param land the drawing over the world, as it was
     * @param got  what changed; those beside it that are not what they were are put in it too
     */
    public static void again(View land, BlockMap drawn, BlockMap got) {
        var cells = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();
        var beside = new BlockMap();
        for (long k : got.cells.keySet().toLongArray()) {
            if (reaches(got.get(k))) cells.add(k);
            for (var d : Direction.values()) {
                long n = BlockPos.offset(k, d);
                if (got.get(n) != null || cells.contains(n) || drawn.loose.contains(n) || !reaches(drawn.get(n))) continue;
                cells.add(n);
                beside.put(n, drawn.get(n), false);
            }
        }
        if (cells.isEmpty()) return;
        beside.cells.forEach((k, s) -> got.put(k, s, false));
        fit(land.level, p -> {
            var s = got.get(p.asLong());
            return s != null ? s : land.get(p);
        }, got, cells);
        beside.cells.forEach((k, s) -> {
            if (got.get(k) == s) got.remove(k);
        });
    }

    private static boolean reaches(@Nullable BlockState s) {
        return s != null && (holds(s) || s.getBlock() instanceof FenceGateBlock);
    }

    /**
     * Each block is asked itself, so those of other mods answer too. The world it is shown has the drawing in it, and nothing it does there happens.
     *
     * @param seen what is in a place, with the drawing over the world
     */
    public static void fit(Level level, Function<BlockPos, BlockState> seen, BlockMap out, Iterable<Long> cells) {
        var world = (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[]{LevelAccessor.class}, (me, m, args) -> {
            // By what they give and take, for in the finished game the names are others.
            if (args != null && args.length == 1 && args[0] instanceof BlockPos p) {
                if (m.getReturnType() == BlockState.class) return seen.apply(p);
                if (m.getReturnType() == FluidState.class) return seen.apply(p).getFluidState();
            }
            if (m.getReturnType() == void.class) return null;
            if (m.getDeclaringClass() == LevelWriter.class) return false;
            try {
                return m.invoke(level, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
        // Twice: how high a wall goes depends on what the one over it became.
        for (int pass = 0; pass < 2; pass++)
            for (long k : cells) {
                var s = out.get(k);
                if (s == null || s.isAir() || s.getProperties().isEmpty()) continue;
                var fit = Block.updateFromNeighbourShapes(s, world, BlockPos.of(k));
                if (fit != s && fit.getBlock() == s.getBlock()) out.put(k, fit, false);
            }
    }
}
