package runo.core;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the blocks of a line became after it was drawn, when others were asked for in their place. Its points can still be moved, and wherever it goes then
 * it is made of those, and not of what it was drawn with.
 *
 * @param with one block for another
 * @param any  what became of the filler that nobody sees, or null while it is still whatever is at hand
 */
public record Dress(Map<Block, BlockState> with, @Nullable BlockState any) {
    public static final Dress NONE = new Dress(Map.of(), null);
    private static final int MOST = 1024;

    /** The same, and after it one more change. */
    public Dress then(Map<Block, BlockState> more, boolean loose) {
        if (more.isEmpty()) return this;
        if (loose) return any != null ? this : new Dress(with, more.values().iterator().next());
        var all = new LinkedHashMap<Block, BlockState>();
        with.forEach((from, to) -> all.put(from, change(more, to)));
        more.forEach(all::putIfAbsent);
        return new Dress(Map.copyOf(all), any == null ? null : change(more, any));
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
     */
    public void put(BlockMap got, View land, BlockMap drawn) {
        if (with.isEmpty() && any == null) return;
        var now = new BlockMap();
        got.cells.forEach((k, s) -> {
            var to = of(s, got.loose.contains(k));
            if (to != s && land.real(net.minecraft.core.BlockPos.getX(k), net.minecraft.core.BlockPos.getY(k), net.minecraft.core.BlockPos.getZ(k)) != s) now.put(k, to, false);
        });
        if (now.isEmpty()) return;
        now.cells.forEach((k, s) -> got.put(k, s, false));
        Joints.again(land, drawn, got);
    }

    public void write(FriendlyByteBuf b) {
        b.writeVarInt(Math.min(with.size(), MOST));
        with.entrySet().stream().limit(MOST).forEach(e -> b.writeVarInt(Block.getId(e.getKey().defaultBlockState())).writeVarInt(Block.getId(e.getValue())));
        b.writeNullable(any, (f, s) -> f.writeVarInt(Block.getId(s)));
    }

    public static Dress read(FriendlyByteBuf b) {
        var with = new LinkedHashMap<Block, BlockState>();
        for (int n = Math.min(b.readVarInt(), MOST); n > 0; n--) {
            var from = Block.stateById(b.readVarInt()).getBlock();
            with.put(from, Block.stateById(b.readVarInt()));
        }
        var any = b.readNullable(f -> Block.stateById(f.readVarInt()));
        return with.isEmpty() && any == null ? NONE : new Dress(Map.copyOf(with), any);
    }
}
