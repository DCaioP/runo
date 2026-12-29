package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * A remembered building. Positions are relative to the corner it was copied from; {@code from} is where it
 * stood, which is what makes moving it possible.
 */
public final class Plan {
    public final BlockMap blocks;
    public final Vec3i size;
    public final BlockPos from;
    public final boolean move;
    /** Blocks left behind: chests, machines and whatever has no item. */
    public final int skipped;

    public Plan(BlockMap blocks, Vec3i size, BlockPos from, boolean move, int skipped) {
        this.blocks = blocks;
        this.size = size;
        this.from = from;
        this.move = move;
        this.skipped = skipped;
    }

    public static Plan capture(View v, BoundingBox box, boolean move) {
        var m = new BlockMap();
        int skipped = 0;
        var at = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++)
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                if (!v.loaded(x, z)) continue;
                for (int y = Math.max(v.minY(), box.minY()); y <= Math.min(v.maxY(), box.maxY()); y++) {
                    var s = v.real(x, y, z);
                    if (s.isAir()) continue;
                    if (move ? Terrain.isOwned(v.level, at.set(x, y, z), s) || !s.getFluidState().isEmpty() && s.canBeReplaced() : Cost.of(s = Cost.plain(s)).impossible()) {
                        skipped++;
                        continue;
                    }
                    if (!move && s.canBeReplaced() && !s.getFluidState().isEmpty()) continue;
                    m.put(x - box.minX(), y - box.minY(), z - box.minZ(), s, false);
                }
            }
        return new Plan(m, new Vec3i(box.getXSpan(), box.getYSpan(), box.getZSpan()), new BlockPos(box.minX(), box.minY(), box.minZ()), move, skipped);
    }

    /** Turns the plan around the middle of its base, which is the block being pointed at. */
    public BlockPos place(BlockPos local, BlockPos target, Rotation rot, Mirror mirror) {
        int cx = size.getX() / 2, cz = size.getZ() / 2;
        var p = StructureTemplate.transform(local.offset(-cx, 0, -cz), mirror, rot, BlockPos.ZERO);
        return p.offset(target);
    }

    public BlockPos place(BlockPos local, Row.Spot s) {
        return place(local, s.at(), s.rotation(), s.flipped());
    }

    /** The building in each of these places. */
    public BlockMap lay(java.util.List<Row.Spot> spots) {
        var m = new BlockMap();
        for (var s : spots)
            for (var e : blocks.cells.long2ObjectEntrySet()) m.put(place(BlockPos.of(e.getLongKey()), s).asLong(), turn(e.getValue(), s.rotation(), s.flipped()), false);
        return m;
    }

    public static BlockState turn(BlockState s, Rotation rot, Mirror mirror) {
        return s.mirror(mirror).rotate(rot);
    }

    // ---- disk, in the format of vanilla structures, which is also what Create's schematics use

    public CompoundTag toStructure() {
        var palette = new ListTag();
        var ids = new java.util.LinkedHashMap<BlockState, Integer>();
        var list = new ListTag();
        blocks.cells.long2ObjectEntrySet().fastForEach(e -> {
            Integer id = ids.get(e.getValue());
            if (id == null) {
                ids.put(e.getValue(), id = ids.size());
                palette.add(NbtUtils.writeBlockState(e.getValue()));
            }
            var b = new CompoundTag();
            b.put("pos", ints(BlockPos.of(e.getLongKey())));
            b.putInt("state", id);
            list.add(b);
        });
        var tag = NbtUtils.addCurrentDataVersion(new CompoundTag());
        tag.put("size", ints(size));
        tag.put("palette", palette);
        tag.put("blocks", list);
        tag.put("entities", new ListTag());
        return tag;
    }

    private static ListTag ints(Vec3i v) {
        var l = new ListTag();
        l.add(net.minecraft.nbt.IntTag.valueOf(v.getX()));
        l.add(net.minecraft.nbt.IntTag.valueOf(v.getY()));
        l.add(net.minecraft.nbt.IntTag.valueOf(v.getZ()));
        return l;
    }

    public static Plan fromStructure(HolderGetter<Block> blocks, CompoundTag tag) {
        var size = tag.getList("size", Tag.TAG_INT);
        var pal = tag.contains("palettes") ? tag.getList("palettes", Tag.TAG_LIST).getList(0) : tag.getList("palette", Tag.TAG_COMPOUND);
        var states = new BlockState[pal.size()];
        for (int i = 0; i < states.length; i++) states[i] = Cost.plain(NbtUtils.readBlockState(blocks, pal.getCompound(i)));
        var m = new BlockMap();
        int skipped = 0;
        var list = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            var b = list.getCompound(i);
            int id = b.getInt("state");
            var p = b.getList("pos", Tag.TAG_INT);
            if (id < 0 || id >= states.length || states[id].isAir()) continue;
            if (Cost.of(states[id]).impossible() || Cost.of(states[id]).free() && states[id].getBlock().asItem() == net.minecraft.world.item.Items.AIR) {
                skipped++;
                continue;
            }
            m.put(p.getInt(0), p.getInt(1), p.getInt(2), states[id], false);
        }
        return new Plan(m, new Vec3i(size.getInt(0), size.getInt(1), size.getInt(2)), BlockPos.ZERO, false, skipped);
    }

    public CompoundTag save() {
        var t = blocks.save();
        t.putIntArray("size", new int[]{size.getX(), size.getY(), size.getZ()});
        t.putLong("from", from.asLong());
        t.putBoolean("move", move);
        t.putInt("skipped", skipped);
        return t;
    }

    public static Plan load(HolderGetter<Block> blocks, CompoundTag t) {
        int[] s = t.getIntArray("size");
        if (s.length != 3) s = new int[]{1, 1, 1};
        return new Plan(BlockMap.load(blocks, t), new Vec3i(s[0], s[1], s[2]), BlockPos.of(t.getLong("from")), t.getBoolean("move"), t.getInt("skipped"));
    }
}
