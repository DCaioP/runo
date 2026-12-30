package runo.core;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A sparse set of block changes: position to the state the world should have there.
 * A "loose" cell is buried on every side, so any filler block of the stock is good enough for it.
 */
public final class BlockMap {
    public static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Where water, or lava, has to go. What becomes of the place is plain air; the other kind of air only says that somebody meant it. */
    public static final BlockState DRY = Blocks.CAVE_AIR.defaultBlockState();
    /** The inside of what was raised with nothing in it: nobody puts anything there, and whatever is there stays. To the hand that draws over it, it is solid all the same; see {@link Husk}. */
    public static final BlockState HOLLOW = Blocks.VOID_AIR.defaultBlockState();

    public final Long2ObjectOpenHashMap<BlockState> cells = new Long2ObjectOpenHashMap<>();
    public final LongOpenHashSet loose = new LongOpenHashSet();
    /** Whether any of it may be {@link #HOLLOW}: most drawings have none, and need not be gone through to know. */
    private boolean hollowed;

    public int size() {
        return cells.size();
    }

    public boolean isHollowed() {
        return hollowed;
    }

    /** How many of its places are left empty on purpose. */
    public int hollows() {
        int n = 0;
        if (hollowed) for (var s : cells.values()) if (s == HOLLOW) n++;
        return n;
    }

    /** Whether there is nothing to do in any of its places. */
    public boolean isIdle() {
        if (!hollowed) return cells.isEmpty();
        for (var s : cells.values()) if (s != HOLLOW) return false;
        return true;
    }

    /** How many of its places there is something to do in. */
    public int built() {
        return size() - hollows();
    }

    /** Everything of another one, without what is known of its loose cells. */
    public void lay(BlockMap m) {
        cells.putAll(m.cells);
        hollowed |= m.hollowed;
    }

    public boolean isEmpty() {
        return cells.isEmpty();
    }

    @Nullable
    public BlockState get(long pos) {
        return cells.get(pos);
    }

    public void put(long pos, BlockState state, boolean isLoose) {
        cells.put(pos, state);
        hollowed |= state == HOLLOW;
        if (isLoose) loose.add(pos);
        else loose.remove(pos);
    }

    public void put(int x, int y, int z, BlockState state, boolean isLoose) {
        put(BlockPos.asLong(x, y, z), state, isLoose);
    }

    public void remove(long pos) {
        cells.remove(pos);
        loose.remove(pos);
    }

    public void clear() {
        cells.clear();
        loose.clear();
        hollowed = false;
    }

    public BlockMap copy() {
        var m = new BlockMap();
        m.lay(this);
        m.loose.addAll(loose);
        return m;
    }

    @Nullable
    public BoundingBox bounds() {
        if (cells.isEmpty()) return null;
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        for (var it = cells.keySet().iterator(); it.hasNext(); ) {
            long p = it.nextLong();
            int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p);
            x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
            x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
        }
        return new BoundingBox(x0, y0, z0, x1, y1, z1);
    }

    /** Whether anything of another map is in a place of this one, or stands right on what this one puts: then it was made for the land that this one leaves. */
    public boolean meets(BlockMap over) {
        var a = bounds();
        var b = over.bounds();
        if (a == null || b == null || a.minX() > b.maxX() || a.maxX() < b.minX() || a.minZ() > b.maxZ() || a.maxZ() < b.minZ() || a.minY() > b.maxY() || a.maxY() + 1 < b.minY()) return false;
        if (over.size() <= size()) {
            for (var e : over.cells.long2ObjectEntrySet()) {
                long k = e.getLongKey();
                if (cells.containsKey(k)) return true;
                var foot = e.getValue().isAir() ? null : cells.get(BlockPos.offset(k, net.minecraft.core.Direction.DOWN));
                if (foot != null && !foot.isAir()) return true;
            }
            return false;
        }
        for (var e : cells.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            if (over.cells.containsKey(k)) return true;
            var head = e.getValue().isAir() ? null : over.cells.get(BlockPos.offset(k, net.minecraft.core.Direction.UP));
            if (head != null && !head.isAir()) return true;
        }
        return false;
    }

    // ---- disk

    public CompoundTag save() {
        var palette = new Object2IntLinkedOpenHashMap<BlockState>();
        var pos = new long[cells.size()];
        var ids = new int[cells.size()];
        int i = 0;
        for (var e : cells.long2ObjectEntrySet()) {
            pos[i] = e.getLongKey();
            Integer known = palette.containsKey(e.getValue()) ? palette.getInt(e.getValue()) : null;
            if (known == null) palette.put(e.getValue(), known = palette.size());
            ids[i++] = known;
        }
        var list = new ListTag();
        palette.keySet().forEach(s -> list.add(NbtUtils.writeBlockState(s)));
        var tag = new CompoundTag();
        tag.put("palette", list);
        tag.putLongArray("pos", pos);
        tag.putIntArray("ids", ids);
        tag.putLongArray("loose", loose.toLongArray());
        return tag;
    }

    public static BlockMap load(HolderGetter<Block> blocks, CompoundTag tag) {
        var m = new BlockMap();
        var list = tag.getList("palette", Tag.TAG_COMPOUND);
        var palette = new BlockState[list.size()];
        for (int i = 0; i < palette.length; i++) palette[i] = NbtUtils.readBlockState(blocks, list.getCompound(i));
        long[] pos = tag.getLongArray("pos");
        int[] ids = tag.getIntArray("ids");
        for (int i = 0; i < Math.min(pos.length, ids.length); i++)
            if (ids[i] >= 0 && ids[i] < palette.length) m.put(pos[i], palette[ids[i]], false);
        for (long p : tag.getLongArray("loose")) if (m.cells.containsKey(p)) m.loose.add(p);
        return m;
    }

    // ---- network: small enough pieces for one packet each

    /** Cells that fit comfortably in one packet. */
    public static final int PART = 20_000;

    public List<BlockMap> split(int max) {
        var out = new ArrayList<BlockMap>();
        var part = new BlockMap();
        for (var e : cells.long2ObjectEntrySet()) {
            part.put(e.getLongKey(), e.getValue(), loose.contains(e.getLongKey()));
            if (part.size() >= max) {
                out.add(part);
                part = new BlockMap();
            }
        }
        if (!part.isEmpty() || out.isEmpty()) out.add(part);
        return out;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(cells.size());
        for (var e : cells.long2ObjectEntrySet()) {
            buf.writeLong(e.getLongKey());
            buf.writeVarInt(Block.getId(e.getValue()) << 1 | (loose.contains(e.getLongKey()) ? 1 : 0));
        }
    }

    public static BlockMap read(FriendlyByteBuf buf) {
        var m = new BlockMap();
        int n = buf.readVarInt();
        for (int i = 0; i < n; i++) {
            long p = buf.readLong();
            int id = buf.readVarInt();
            m.put(p, Block.stateById(id >> 1), (id & 1) == 1);
        }
        return m;
    }
}
