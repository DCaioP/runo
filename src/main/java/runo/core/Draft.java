package runo.core;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

/** A drawing over the world that nobody has paid for yet. */
public final class Draft {
    /** A block that comes from another place instead of from the stock. */
    public record Move(long src, Rotation rot, Mirror mirror) {}

    public final ResourceKey<Level> dim;
    public final BlockMap map = new BlockMap();
    /** Destination to origin, for buildings being moved. */
    public final Long2ObjectOpenHashMap<Move> moves = new Long2ObjectOpenHashMap<>();
    public final LongOpenHashSet sources = new LongOpenHashSet();
    /** Blocks drawn by the Mountain rune, for the last chapter. */
    public int mountain;
    /** The rune it was last drawn with, by the place of its page, or -1: it is told from the others by that. */
    public int rune = -1;
    /** The lines in it whose points can still be moved, in the order in which they were drawn. */
    public java.util.List<Strand> strands = java.util.List.of();
    /** What was left out of it, but for what those lines keep to themselves. */
    public Left left = Left.NONE;
    /** Grows with every change, so anything computed from the draft knows when it is stale. */
    public int version;

    public Draft(ResourceKey<Level> dim) {
        this.dim = dim;
    }

    public boolean isEmpty() {
        return map.isEmpty();
    }

    public boolean isPinned(long pos) {
        return moves.containsKey(pos) || sources.contains(pos);
    }

    public void addMove(long dst, Move m) {
        moves.put(dst, m);
        sources.add(m.src);
    }

    /** All that was left out of it. */
    public Left out() {
        var all = left;
        for (var s : strands) all = all.and(s.out());
        return all;
    }

    /** The lines in it are not to be moved any more. */
    public void settle() {
        left = out().without(map.cells.keySet()); // what was drawn over them since is what counts there
        strands = java.util.List.of();
    }

    /** Whether another one can become part of this: a building that is moved goes whole, and there is one in a drawing at most. */
    public boolean takes(Draft other) {
        return dim == other.dim && moves.isEmpty() && other.moves.isEmpty();
    }

    /** Lays another one over this: where both have something, it is the other that counts. */
    public void lay(Draft over) {
        for (var e : over.map.cells.long2ObjectEntrySet()) map.put(e.getLongKey(), e.getValue(), over.map.loose.contains(e.getLongKey()));
        left = left.and(over.left).without(map.cells.keySet());
        mountain += over.mountain;
        if (over.rune >= 0) rune = over.rune;
        version++;
    }

    public BlockPos center() {
        var b = map.bounds();
        return b == null ? BlockPos.ZERO : b.getCenter();
    }

    /** Distance on the ground from the draft to a point; 0 when standing over it. */
    public double distance(BlockPos p) {
        var b = map.bounds();
        return b == null ? 0 : distance(b, p);
    }

    public static double distance(BoundingBox b, BlockPos p) {
        double dx = Math.max(0, Math.max(b.minX() - p.getX(), p.getX() - b.maxX())), dz = Math.max(0, Math.max(b.minZ() - p.getZ(), p.getZ() - b.maxZ()));
        return Math.hypot(dx, dz);
    }

    public CompoundTag save() {
        var t = map.save();
        t.putString("dim", dim.location().toString());
        t.putInt("mountain", mountain);
        t.putInt("rune", rune);
        var l = new ListTag();
        moves.long2ObjectEntrySet().fastForEach(e -> {
            var m = new CompoundTag();
            m.putLong("d", e.getLongKey());
            m.putLong("s", e.getValue().src);
            m.putByte("r", (byte) (e.getValue().rot.ordinal() | e.getValue().mirror.ordinal() << 2));
            l.add(m);
        });
        t.put("moves", l);
        var out = out();
        if (!out.isEmpty()) t.put("left", out.save());
        return t;
    }

    @Nullable
    public static Draft load(HolderGetter<Block> blocks, CompoundTag t) {
        var id = ResourceLocation.tryParse(t.getString("dim"));
        if (id == null) return null;
        var d = new Draft(ResourceKey.create(Registries.DIMENSION, id));
        var m = BlockMap.load(blocks, t);
        d.map.cells.putAll(m.cells);
        d.map.loose.addAll(m.loose);
        d.mountain = t.getInt("mountain");
        d.rune = t.contains("rune") ? t.getInt("rune") : -1;
        d.left = Left.load(blocks, t.getList("left", Tag.TAG_COMPOUND));
        for (Tag x : t.getList("moves", Tag.TAG_COMPOUND)) {
            var c = (CompoundTag) x;
            int r = c.getByte("r");
            d.addMove(c.getLong("d"), new Move(c.getLong("s"), Rotation.values()[r & 3], Mirror.values()[Math.min(2, r >> 2 & 3)]));
        }
        return d;
    }
}
