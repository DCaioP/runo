package runo.core;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * What the blocks of a line became after it was drawn, when others were asked for in their place. Its points can still be moved, and wherever it goes then
 * it is made of those, and not of what it was drawn with.
 *
 * @param with one block for another
 * @param any  what became of the filler that nobody sees, or null while it is still whatever is at hand
 * @param out  those that are left out, by what the line was drawn with: wherever it goes, the land stays as it is in their places. Air stands for the filler
 */
public record Dress(Map<Block, BlockState> with, @Nullable BlockState any, Set<Block> out) {
    public static final Dress NONE = new Dress(Map.of(), null, Set.of());
    private static final int MOST = 1024;

    /** The same, and after it one more change. */
    public Dress then(Map<Block, BlockState> more, boolean loose) {
        if (more.isEmpty()) return this;
        if (loose) return any != null ? this : new Dress(with, more.values().iterator().next(), out);
        var all = new LinkedHashMap<Block, BlockState>();
        with.forEach((from, to) -> all.put(from, out.contains(from) ? to : change(more, to))); // what is not there does not become anything else
        more.forEach((from, to) -> {
            if (!out.contains(from)) all.putIfAbsent(from, to);
        });
        return new Dress(Map.copyOf(all), any == null || out.contains(Blocks.AIR) ? any : change(more, any), out);
    }

    /** The same without one of the blocks that it is made of now. */
    public Dress without(Block b) {
        var all = new HashSet<>(out);
        with.forEach((from, to) -> {
            if (to.is(b)) all.add(from);
        });
        if (!with.containsKey(b)) all.add(b);
        if (any != null && any.is(b)) all.add(Blocks.AIR);
        return new Dress(with, any, Set.copyOf(all));
    }

    /** And with it again. */
    public Dress back(Block b) {
        if (out.isEmpty()) return this;
        var all = new HashSet<>(out);
        all.removeIf(from -> from == Blocks.AIR ? any != null && any.is(b) : with.containsKey(from) ? with.get(from).is(b) : from == b);
        return new Dress(with, any, Set.copyOf(all));
    }

    private static BlockState change(Map<Block, BlockState> with, BlockState s) {
        return as(with.get(s.getBlock()), s);
    }

    private static BlockState as(@Nullable BlockState to, BlockState s) {
        return s.isAir() || to == null || !Choice.follows(to, s) ? s : Choice.dress(to, s);
    }

    public BlockState of(BlockState s, boolean loose) {
        return as(loose ? any : with.get(s.getBlock()), s);
    }

    /**
     * What is about to be drawn, in the blocks of now. What is in the world already like that is no part of the drawing, and stays as it is.
     *
     * @param land the drawing over the world, without what is about to be drawn
     * @return what would have been there and is left out, with whatever stood on it
     */
    public Left put(BlockMap got, View land, BlockMap drawn) {
        if (with.isEmpty() && any == null && out.isEmpty()) return Left.NONE;
        var now = new BlockMap();
        var bare = new Long2ObjectOpenHashMap<Block>();
        got.cells.forEach((k, s) -> {
            boolean loose = got.loose.contains(k);
            var to = of(s, loose);
            boolean goes = !s.isAir() && out.contains(loose ? Blocks.AIR : s.getBlock());
            if (!goes && to == s) return;
            var real = real(land, k);
            if (real == s || goes && real == to) return;
            if (goes) bare.put((long) k, to.getBlock());
            if (to != s) now.put(k, to, false);
        });
        if (now.isEmpty() && bare.isEmpty()) return Left.NONE;
        now.cells.forEach((k, s) -> got.put(k, s, false));
        var left = bare.isEmpty() ? Left.NONE : takeOut(got, land, drawn, bare);
        Joints.again(land, drawn, got);
        for (long k : bare.keySet()) got.put(k, real(land, k), false); // a fence of the world itself is nobody's to turn
        return left;
    }

    private static Left takeOut(BlockMap got, View land, BlockMap drawn, Long2ObjectOpenHashMap<Block> bare) {
        java.util.function.LongFunction<BlockState> seen = k -> got.get(k) != null ? got.get(k) : drawn.get(k);
        Props.fall(land, seen, k -> false, bare);
        var left = new Left.Making();
        bare.forEach((k, of) -> left.put(of, k, seen.apply(k)));
        var logs = Leave.logs(bare.keySet(), seen);
        bare.keySet().forEach((long k) -> got.put(k, real(land, k), false));
        Props.keepLeaves(seen, logs, bare::containsKey, got);
        return left.done();
    }

    private static BlockState real(View land, long k) {
        return land.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
    }

    public void write(FriendlyByteBuf b) {
        b.writeVarInt(Math.min(with.size(), MOST));
        with.entrySet().stream().limit(MOST).forEach(e -> b.writeVarInt(Block.getId(e.getKey().defaultBlockState())).writeVarInt(Block.getId(e.getValue())));
        b.writeNullable(any, (f, s) -> f.writeVarInt(Block.getId(s)));
        b.writeVarInt(Math.min(out.size(), MOST));
        out.stream().limit(MOST).forEach(x -> b.writeVarInt(Block.getId(x.defaultBlockState())));
    }

    public static Dress read(FriendlyByteBuf b) {
        var with = new LinkedHashMap<Block, BlockState>();
        for (int n = Math.min(b.readVarInt(), MOST); n > 0; n--) {
            var from = Block.stateById(b.readVarInt()).getBlock();
            with.put(from, Block.stateById(b.readVarInt()));
        }
        var any = b.readNullable(f -> Block.stateById(f.readVarInt()));
        var out = new HashSet<Block>();
        for (int n = Math.min(b.readVarInt(), MOST); n > 0; n--) out.add(Block.stateById(b.readVarInt()).getBlock());
        return with.isEmpty() && any == null && out.isEmpty() ? NONE : new Dress(Map.copyOf(with), any, Set.copyOf(out));
    }
}
