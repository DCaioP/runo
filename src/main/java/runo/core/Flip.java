package runo.core;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/**
 * A mirror that stands in the land: what is drawn on one side of it appears on the other, or two of them, and then in all four corners. Where it stands is
 * counted in half blocks, for it can go through the middle of a block or between two.
 *
 * @param x whether east and west change places, and {@code x2} is twice the middle between them
 * @param z the same for north and south
 */
public record Flip(int x2, int z2, boolean x, boolean z) {
    /** Nothing further apart than this can be in one drawing: so far from it, the mirror rests. */
    public boolean near(BlockPos a, int side) {
        return (!x || Math.abs(2L * a.getX() - x2) < side) && (!z || Math.abs(2L * a.getZ() - z2) < side);
    }

    public int x(int at) {
        return x ? x2 - at : at;
    }

    public int z(int at) {
        return z ? z2 - at : at;
    }

    public BlockPos at(BlockPos p) {
        return new BlockPos(x(p.getX()), p.getY(), z(p.getZ()));
    }

    public BlockState at(BlockState s) {
        if (x) s = s.mirror(Mirror.FRONT_BACK);
        return z ? s.mirror(Mirror.LEFT_RIGHT) : s;
    }

    public Direction at(Direction d) {
        return d.getAxis() == Direction.Axis.X && x || d.getAxis() == Direction.Axis.Z && z ? d.getOpposite() : d;
    }

    public BlockMap at(BlockMap m) {
        var out = new BlockMap();
        for (var e : m.cells.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            out.put(x(BlockPos.getX(k)), BlockPos.getY(k), z(BlockPos.getZ(k)), at(e.getValue()), m.loose.contains(k));
        }
        return out;
    }

    /** Each of the other sides: one, or three when there are two mirrors. */
    public List<Flip> images() {
        return x && z ? List.of(new Flip(x2, z2, true, false), new Flip(x2, z2, false, true), this) : List.of(this);
    }

    /** What a stroke draws, on every side there is. */
    public static BlockMap draw(Op op, View v, @Nullable Flip f, int side) {
        return draw(op.a(), op::apply, v, f, side, op.hollow(), op.erase());
    }

    /**
     * The same hand moves on the other side, over the land that is there, and as it moved here: a mountain that has its shape from where it stands is the
     * same mountain over there. Where both would draw, each side is of the hand that is on it, so that it is the same on either.
     */
    public static BlockMap draw(BlockPos from, Function<View, BlockMap> hand, View v, @Nullable Flip f, int side) {
        return draw(from, hand, v, f, side, false, false);
    }

    private static BlockMap draw(BlockPos from, Function<View, BlockMap> hand, View v, @Nullable Flip f, int side, boolean hollow, boolean erase) {
        var all = both(from, hand, v, f, side);
        Husk.fit(v, all, hollow, erase); // only now: what is inside is known once all the sides are there
        return all;
    }

    private static BlockMap both(BlockPos from, Function<View, BlockMap> hand, View v, @Nullable Flip f, int side) {
        var own = hand.apply(v);
        if (f == null || !f.x && !f.z || !f.near(from, side)) return own;
        var out = new BlockMap();
        var given = new Long2IntOpenHashMap();
        given.defaultReturnValue(9);
        f.lay(own, 0, from, out, given);
        for (var i : f.images()) f.lay(i.at(hand.apply(v.flipped(i))), (i.x ? 1 : 0) | (i.z ? 2 : 0), from, out, given);
        return out;
    }

    private void lay(BlockMap m, int who, BlockPos from, BlockMap out, Long2IntOpenHashMap given) {
        for (var e : m.cells.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            int rank = who ^ ((x && over(from.getX(), BlockPos.getX(k), x2) ? 1 : 0) | (z && over(from.getZ(), BlockPos.getZ(k), z2) ? 2 : 0));
            if (given.get(k) <= rank) continue;
            given.put(k, rank);
            out.put(k, e.getValue(), m.loose.contains(k));
        }
    }

    private static boolean over(int from, int at, int middle) {
        return 2 * at != middle && 2 * from > middle != 2 * at > middle;
    }

    // ---- wire and disk

    public void write(FriendlyByteBuf b) {
        b.writeVarInt(x2).writeVarInt(z2).writeByte(bits());
    }

    public static Flip read(FriendlyByteBuf b) {
        return of(b.readVarInt(), b.readVarInt(), b.readByte());
    }

    public int[] save() {
        return new int[]{x2, z2, bits()};
    }

    @Nullable
    public static Flip load(int[] n) {
        return n.length == 3 ? of(n[0], n[1], n[2]) : null;
    }

    /** What a click says of it, together with the block: which ways it goes, and whether it stands in the middle of the block or on its far edge. */
    public int bits() {
        return (x ? 1 : 0) | (z ? 2 : 0) | (x2 & 1) << 2 | (z2 & 1) << 3;
    }

    public BlockPos block(int y) {
        return new BlockPos(x2 >> 1, y, z2 >> 1);
    }

    public static Flip at(BlockPos p, int bits) {
        return of(2 * p.getX() + (bits >> 2 & 1), 2 * p.getZ() + (bits >> 3 & 1), bits);
    }

    private static Flip of(int x2, int z2, int bits) {
        return new Flip(x2, z2, (bits & 1) != 0, (bits & 2) != 0);
    }
}
