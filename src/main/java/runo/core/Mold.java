package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * How somebody wants their ways to be: a piece of one, which the trail lays again and again from its first post to its last. It is seen from behind, going
 * north: sides are counted from the middle, to the right, and heights from the floor. Never changes: every change gives another one.
 */
public final class Mold {
    /** Places to each side of the middle, over the floor and under it; and how long a piece can be. */
    public static final int HALF = 5, UP = 6, DOWN = 2, WIDE = 2 * HALF + 1, HIGH = UP + DOWN + 1, LONG = 16;
    /** Molds in one book, kinds of blocks in a mold, and letters in its name. */
    public static final int MOST = 12, KINDS = 64, NAME = 32;
    /** For every slice at once. */
    public static final int ALL = -1;
    /** What is ready made has the name of a text, for it is read in the language of whoever reads it. */
    public static final String READY = "runo.mold.";

    public final String name;
    public final int length;
    private final BlockState[] cells;
    private final boolean[] feet;

    private Mold(String name, int length, BlockState[] cells, boolean[] feet) {
        this.name = name.substring(0, Math.min(name.length(), NAME));
        this.length = length;
        this.cells = cells;
        this.feet = feet;
    }

    public static Mold empty(String name) {
        return new Mold(name, 1, new BlockState[WIDE * HIGH], new boolean[WIDE]);
    }

    private static int cell(int side, int up, int along) {
        return (along * HIGH + up + DOWN) * WIDE + side + HALF;
    }

    public static boolean fits(int side, int up) {
        return Math.abs(side) <= HALF && up >= -DOWN && up <= UP;
    }

    // ---- what is in it

    /** Null where the mold has nothing to say: the land under a path stays as it is, and over the floor there is air. */
    @Nullable
    public BlockState at(int side, int up, int along) {
        return fits(side, up) ? cells[cell(side, up, along)] : null;
    }

    /** Whether what is lowest there goes on down to the ground, under a bridge. */
    public boolean foot(int side, int along) {
        return feet[along * WIDE + side + HALF];
    }

    /** The farthest from the middle there is anything. */
    public int half() {
        int h = 0;
        for (int i = 0; i < cells.length; i++) if (cells[i] != null) h = Math.max(h, Math.abs(i % WIDE - HALF));
        return h;
    }

    /** The highest place in use over that side in any slice; {@link #DOWN} below the floor and one more where there is none. */
    public int top(int side) {
        for (int up = UP; up >= -DOWN; up--) for (int j = 0; j < length; j++) if (at(side, up, j) != null) return up;
        return -DOWN - 1;
    }

    /** The lowest one of a slice, or one over the highest there could be. */
    public int bottom(int side, int along) {
        for (int up = -DOWN; up <= UP; up++) if (at(side, up, along) != null) return up;
        return UP + 1;
    }

    public boolean isEmpty() {
        return Arrays.stream(cells).allMatch(java.util.Objects::isNull);
    }

    /** What it is made of, the most common first. */
    public List<Block> kinds() {
        var n = new java.util.LinkedHashMap<Block, Integer>();
        for (var s : cells) if (s != null) n.merge(s.getBlock(), 1, Integer::sum);
        return n.entrySet().stream().sorted(java.util.Map.Entry.<Block, Integer>comparingByValue().reversed()).map(java.util.Map.Entry::getKey).toList();
    }

    /** Whether two slices are the same on that side. */
    boolean same(int side, int one, int other) {
        for (int up = -DOWN; up <= UP; up++) if (at(side, up, one) != at(side, up, other)) return false;
        return foot(side, one) == foot(side, other);
    }

    /** The slice that is most like the others on that side: what the way is between its posts. */
    int calm(int side) {
        int best = 0, most = 0;
        for (int j = 0; j < length; j++) {
            int n = 0;
            for (int k = 0; k < length; k++) if (same(side, j, k)) n++;
            if (n > most) {
                most = n;
                best = j;
            }
        }
        return best;
    }

    /** Whether a slice stands alone on that side, as a post does: along a bend there has to be one of it, neither none nor two. */
    boolean alone(int side, int along) {
        return length > 1 && !same(side, along, (along + 1) % length) && !same(side, along, (along + length - 1) % length) && !same(side, along, calm(side));
    }

    /** Whether it is a piece of a rail: a fence that holds on to what is beside it, or the post it goes on from. */
    boolean rail(int side, int along) {
        int calm = calm(side);
        for (int up = 1; up <= UP; up++) if (at(side, up, calm) != null && Joints.holds(at(side, up, calm)) && at(side, up, along) != null) return true;
        return false;
    }

    // ---- changing it

    /** The same with another block there, or none; {@code along} can be {@link #ALL}. */
    public Mold put(int side, int up, int along, @Nullable BlockState s) {
        if (!fits(side, up) || along >= length) return this;
        s = clean(s);
        var c = cells.clone();
        for (int j = along == ALL ? 0 : along; j <= (along == ALL ? length - 1 : along); j++) c[cell(side, up, j)] = s;
        return Arrays.equals(c, cells) || s != null && kinds(c).size() > KINDS ? this : new Mold(name, length, c, feet);
    }

    public Mold foot(int side, int along, boolean on) {
        if (Math.abs(side) > HALF || along >= length) return this;
        var f = feet.clone();
        for (int j = along == ALL ? 0 : along; j <= (along == ALL ? length - 1 : along); j++) f[j * WIDE + side + HALF] = on;
        return Arrays.equals(f, feet) ? this : new Mold(name, length, cells, f);
    }

    /** Longer, with more of what there is between the posts; or shorter. */
    public Mold length(int to) {
        to = Math.max(1, Math.min(LONG, to));
        if (to == length) return this;
        var c = Arrays.copyOf(cells, to * HIGH * WIDE);
        var f = Arrays.copyOf(feet, to * WIDE);
        for (int side = -HALF; side <= HALF; side++) {
            int calm = calm(side);
            for (int j = length; j < to; j++) {
                for (int up = -DOWN; up <= UP; up++) c[cell(side, up, j)] = at(side, up, calm);
                f[j * WIDE + side + HALF] = foot(side, calm);
            }
        }
        return new Mold(name, to, c, f);
    }

    public Mold named(String to) {
        return new Mold(to, length, cells, feet);
    }

    private static Set<BlockState> kinds(BlockState[] cells) {
        var k = new LinkedHashSet<BlockState>();
        for (var s : cells) if (s != null) k.add(s);
        return k;
    }

    // ---- the blocks themselves

    /** Whether a block can be part of a way: an item pays for it, all of it is in one place, and it keeps nothing inside. */
    public static boolean can(BlockState s) {
        var price = Cost.of(s);
        return !s.hasBlockEntity() && !price.free() && !price.impossible() && price.item().getItem() instanceof BlockItem && s.getFluidState().isEmpty() && !s.is(Blocks.WATER)
                && !s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !s.hasProperty(BlockStateProperties.BED_PART) && s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 0;
    }

    /** As it is kept: without what no item gives. */
    @Nullable
    public static BlockState clean(@Nullable BlockState s) {
        if (s == null || s.isAir()) return null;
        s = Terrain.clean(Cost.plain(s));
        if (Joints.holds(s)) s = s.getBlock().defaultBlockState(); // what it holds on to is seen where it is put
        if (s.hasProperty(BlockStateProperties.WATERLOGGED)) s = s.setValue(BlockStateProperties.WATERLOGGED, false);
        if (s.hasProperty(BlockStateProperties.PERSISTENT)) s = s.setValue(BlockStateProperties.PERSISTENT, true);
        return can(s) ? s : null;
    }

    /** Every one there is, in the order of the game. */
    public static List<Block> all() {
        var all = new ArrayList<Block>();
        for (var i : BuiltInRegistries.ITEM) if (i instanceof BlockItem b && clean(b.getBlock().defaultBlockState()) != null) all.add(b.getBlock());
        return all;
    }

    /** What can be turned of a block by whoever puts it. */
    private static final Set<String> TURNS = Set.of("facing", "axis", "half", "type", "hanging", "face", "open", "rotation");

    /** Every way that block can lie. */
    public static List<BlockState> turns(BlockState s) {
        var all = new ArrayList<BlockState>(List.of(s.getBlock().withPropertiesOf(s)));
        for (var p : s.getProperties()) if (TURNS.contains(p.getName())) spread(all, p);
        return all;
    }

    private static <T extends Comparable<T>> void spread(List<BlockState> all, Property<T> p) {
        var was = List.copyOf(all);
        all.clear();
        for (var s : was) for (var v : p.getPossibleValues()) all.add(s.setValue(p, v));
    }

    public static BlockState turned(BlockState s, int by) {
        var all = turns(s);
        return all.get(Math.floorMod(all.indexOf(s) + by, all.size()));
    }

    /** The same on the other side of the way. */
    @SuppressWarnings("deprecation")
    public static BlockState across(BlockState s) {
        return s.mirror(Mirror.FRONT_BACK);
    }

    /** From how it lies in the mold to how it lies in a way that goes over there. */
    static Rotation towards(Direction way) {
        return switch (way) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    // ---- where one comes from

    /** A piece of what stands in the world, seen by somebody who looks that way. Null when it is too wide, too high or too long, or when there is nothing in it. */
    @Nullable
    public static Mold of(View v, BoundingBox box, Direction way, String name) {
        boolean ns = way.getAxis() == Direction.Axis.Z;
        int wide = ns ? box.getXSpan() : box.getZSpan(), length = ns ? box.getZSpan() : box.getXSpan(), high = box.getYSpan();
        if (wide > WIDE || length > LONG || high > HIGH) return null;
        var right = way.getClockWise();
        var start = new BlockPos(way.getStepX() + right.getStepX() > 0 ? box.minX() : box.maxX(), box.minY(), way.getStepZ() + right.getStepZ() > 0 ? box.minZ() : box.maxZ());
        var back = towards(way) == Rotation.CLOCKWISE_90 ? Rotation.COUNTERCLOCKWISE_90 : towards(way) == Rotation.COUNTERCLOCKWISE_90 ? Rotation.CLOCKWISE_90 : towards(way);
        // The floor is the layer there is most of, near the bottom; with as much of two, the upper one.
        int floor = 0, most = -1;
        for (int y = 0; y < Math.min(high, DOWN + 1); y++) {
            int n = 0;
            for (int i = 0; i < wide; i++) for (int j = 0; j < length; j++) if (!v.real(start.getX() + right.getStepX() * i + way.getStepX() * j, start.getY() + y, start.getZ() + right.getStepZ() * i + way.getStepZ() * j).isAir()) n++;
            if (n < most) continue;
            most = n;
            floor = y;
        }
        floor = Math.max(floor, high - 1 - UP);
        var m = empty(name).length(length);
        for (int i = 0; i < wide; i++)
            for (int j = 0; j < length; j++)
                for (int y = 0; y < high; y++) {
                    var s = v.real(start.getX() + right.getStepX() * i + way.getStepX() * j, start.getY() + y, start.getZ() + right.getStepZ() * i + way.getStepZ() * j);
                    m = m.put(i - wide / 2, y - floor, j, s.rotate(back));
                }
        return m.isEmpty() ? null : m;
    }

    /** What every book begins with, to be used, changed or thrown away. */
    public static List<Mold> ready() {
        return List.of(street(), wood(), stone(), covered(), mine());
    }

    /** All there is to choose from: what books begin with, and what came later and is in none until it is used. */
    public static List<Mold> examples() {
        var all = new ArrayList<>(ready());
        all.addAll(List.of(garden(), lane(), wall()));
        return all;
    }

    /** Whether it has pillars of its own. */
    boolean stands() {
        for (boolean f : feet) if (f) return true;
        return false;
    }

    /** What it is laid over best: a way with pillars wants to be a bridge, and one with beams over it to go through the rock. */
    public int wants() {
        if (stands()) return Op.BRIDGE;
        return name.equals(READY + "mine") ? Op.TUNNEL : Op.GROUND;
    }

    private static BlockState of(Block b) {
        return b.defaultBlockState();
    }

    private Mold both(int side, int up, int along, BlockState s) {
        return put(side, up, along, s).put(-side, up, along, across(s));
    }

    private Mold feet(int side, int along) {
        return foot(side, along, true).foot(-side, along, true);
    }

    private static BlockState along(Block log, Direction.Axis a) {
        return of(log).setValue(BlockStateProperties.AXIS, a);
    }

    private static BlockState stairs(Block b, Direction facing, boolean hung) {
        return of(b).setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.HALF, hung ? net.minecraft.world.level.block.state.properties.Half.TOP : net.minecraft.world.level.block.state.properties.Half.BOTTOM);
    }

    private static final BlockState HUNG = Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true);

    /** Cobbles between two kerbs, with a lamp every eight blocks. */
    private static Mold street() {
        var m = empty(READY + "street").length(8);
        for (int i = 0; i < 2; i++) m = m.both(i, 0, ALL, of(i == 0 ? Blocks.STONE_BRICKS : Blocks.COBBLESTONE));
        return m.both(2, 0, ALL, of(Blocks.POLISHED_ANDESITE)).both(3, 0, 0, of(Blocks.COBBLESTONE)).both(3, 1, 0, of(Blocks.COBBLESTONE_WALL)).both(3, 2, 0, of(Blocks.SPRUCE_FENCE)).both(3, 3, 0, of(Blocks.SPRUCE_FENCE)).both(3, 4, 0, of(Blocks.LANTERN));
    }

    /** Planks between two beams, a fence, and a pile under each of its lamps. */
    private static Mold wood() {
        var m = empty(READY + "wood").length(6);
        for (int i = 0; i < 2; i++) m = m.both(i, 0, ALL, of(Blocks.OAK_PLANKS));
        return m.both(2, 0, ALL, along(Blocks.SPRUCE_LOG, Direction.Axis.Z)).both(2, 1, ALL, of(Blocks.OAK_FENCE)).both(2, 0, 0, along(Blocks.SPRUCE_LOG, Direction.Axis.Y)).both(2, 1, 0, along(Blocks.SPRUCE_LOG, Direction.Axis.Y))
                .both(2, 2, 0, of(Blocks.LANTERN)).feet(2, 0);
    }

    /** Bricks with a wall to lean on, corbels under it, and thick piers. */
    private static Mold stone() {
        var m = empty(READY + "stone").length(8);
        for (int i = 0; i < 3; i++) m = m.both(i, 0, ALL, of(i == 0 ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE)).both(i, -1, ALL, of(Blocks.STONE_BRICKS));
        m = m.both(3, 0, ALL, of(Blocks.STONE_BRICKS)).both(3, 1, ALL, of(Blocks.STONE_BRICK_WALL)).both(3, -1, ALL, stairs(Blocks.STONE_BRICK_STAIRS, Direction.WEST, true));
        for (int j = 0; j < 2; j++) m = m.both(2, -2, j, of(Blocks.STONE_BRICKS)).feet(2, j).both(1, -2, j, of(Blocks.STONE_BRICKS)).feet(1, j).both(0, -2, j, of(Blocks.STONE_BRICKS)).feet(0, j);
        return m.both(3, 1, 0, of(Blocks.CHISELED_STONE_BRICKS)).both(3, 2, 0, of(Blocks.LANTERN));
    }

    /** With a roof over it, and a lamp under the ridge. */
    private static Mold covered() {
        var m = empty(READY + "covered").length(5);
        for (int i = 0; i < 3; i++) m = m.both(i, 0, ALL, of(i == 2 ? Blocks.SPRUCE_PLANKS : Blocks.BIRCH_PLANKS));
        m = m.both(2, 1, ALL, of(Blocks.SPRUCE_FENCE)).both(3, 4, ALL, stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST, false)).both(2, 5, ALL, stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST, false)).both(1, 6, ALL, stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST, false))
                .both(0, 6, ALL, of(Blocks.DARK_OAK_PLANKS)).both(2, 4, ALL, along(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z)).both(1, 5, ALL, of(Blocks.DARK_OAK_PLANKS));
        for (int up = 1; up < 4; up++) m = m.both(2, up, 0, along(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Y));
        return m.put(0, 5, 0, HUNG).feet(2, 0);
    }

    /** Beams that hold a mine up. */
    private static Mold mine() {
        var m = empty(READY + "mine").length(5);
        for (int i = 0; i < 3; i++) m = m.both(i, 0, ALL, of(i == 0 ? Blocks.SPRUCE_PLANKS : Blocks.GRAVEL));
        for (int up = 1; up < 4; up++) m = m.both(2, up, 0, along(Blocks.SPRUCE_LOG, Direction.Axis.Y));
        for (int i = 0; i < 3; i++) m = m.both(i, 4, 0, along(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X));
        return m.put(0, 3, 0, HUNG);
    }

    /** Gravel and old stones between two hedges, with a lamp now and then. */
    private static Mold garden() {
        var m = empty(READY + "garden").length(7).put(0, 0, ALL, of(Blocks.GRAVEL)).both(1, 0, ALL, of(Blocks.MOSSY_COBBLESTONE)).both(2, 1, ALL, clean(of(Blocks.AZALEA_LEAVES)));
        for (int j : new int[]{2, 5}) m = m.both(1, 0, j, of(Blocks.GRAVEL)).put(0, 0, j, of(Blocks.MOSSY_COBBLESTONE)).both(2, 1, j, clean(of(Blocks.FLOWERING_AZALEA_LEAVES)));
        return m.both(2, 1, 0, of(Blocks.MOSSY_COBBLESTONE_WALL)).both(2, 2, 0, of(Blocks.LANTERN));
    }

    /** Hard earth between two fences, as it goes through fields. */
    private static Mold lane() {
        var m = empty(READY + "lane").length(6).put(0, 0, ALL, of(Blocks.PACKED_MUD)).both(1, 0, ALL, of(Blocks.COARSE_DIRT)).both(2, 1, ALL, of(Blocks.OAK_FENCE));
        return m.put(0, 0, 1, of(Blocks.COARSE_DIRT)).both(1, 0, 3, of(Blocks.PACKED_MUD)).both(2, 1, 0, along(Blocks.OAK_LOG, Direction.Axis.Y));
    }

    /** Around a town, to be walked on. */
    private static Mold wall() {
        var m = empty(READY + "wall").length(8);
        for (int up = 0; up < 5; up++) m = m.both(2, up, ALL, of(up == 0 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS));
        for (int i = 0; i < 2; i++) for (int up = 0; up < 4; up++) m = m.both(i, up, ALL, of(up == 3 ? Blocks.STONE_BRICKS : Blocks.COBBLESTONE));
        for (int j : new int[]{0, 1, 4, 5}) m = m.both(2, 5, j, of(Blocks.STONE_BRICKS));
        return m.both(2, 6, 0, of(Blocks.LANTERN));
    }

    // ---- wire and disk

    private record Packed(List<BlockState> kinds, byte[] cells, byte[] feet) {}

    private Packed pack() {
        var kinds = List.copyOf(kinds(cells));
        var c = new byte[cells.length];
        for (int i = 0; i < c.length; i++) c[i] = (byte) (cells[i] == null ? 0 : kinds.indexOf(cells[i]) + 1);
        var f = new byte[feet.length];
        for (int i = 0; i < f.length; i++) f[i] = (byte) (feet[i] ? 1 : 0);
        return new Packed(kinds, c, f);
    }

    /** Whatever comes from outside is looked at again: only what could have been put there by hand stays. */
    private static Mold unpack(String name, int length, List<BlockState> kinds, byte[] c, byte[] f) {
        length = Math.max(1, Math.min(LONG, length));
        var clean = kinds.stream().limit(KINDS).map(Mold::clean).toList();
        var cells = new BlockState[length * HIGH * WIDE];
        for (int i = 0; i < Math.min(c.length, cells.length); i++) if (c[i] > 0 && c[i] <= clean.size()) cells[i] = clean.get(c[i] - 1);
        var feet = new boolean[length * WIDE];
        for (int i = 0; i < Math.min(f.length, feet.length); i++) feet[i] = f[i] != 0;
        return new Mold(name, length, cells, feet);
    }

    public void write(FriendlyByteBuf b) {
        var p = pack();
        b.writeUtf(name, NAME).writeByte(length);
        b.writeCollection(p.kinds, (f, s) -> f.writeVarInt(Block.getId(s)));
        b.writeByteArray(p.cells).writeByteArray(p.feet);
    }

    public static Mold read(FriendlyByteBuf b) {
        return unpack(b.readUtf(NAME), b.readByte(), b.readCollection(n -> new ArrayList<>(Math.min(n, KINDS)), f -> Block.stateById(f.readVarInt())), b.readByteArray(LONG * HIGH * WIDE), b.readByteArray(LONG * WIDE));
    }

    public CompoundTag save() {
        var p = pack();
        var t = new CompoundTag();
        t.putString("name", name);
        t.putInt("length", length);
        var k = new ListTag();
        p.kinds.forEach(s -> k.add(NbtUtils.writeBlockState(s)));
        t.put("kinds", k);
        t.putByteArray("cells", p.cells);
        t.putByteArray("feet", p.feet);
        return t;
    }

    public static Mold load(HolderGetter<Block> blocks, CompoundTag t) {
        var k = new ArrayList<BlockState>();
        for (Tag x : t.getList("kinds", Tag.TAG_COMPOUND)) k.add(NbtUtils.readBlockState(blocks, (CompoundTag) x));
        return unpack(t.getString("name"), t.getInt("length"), k, t.getByteArray("cells"), t.getByteArray("feet"));
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof Mold m && length == m.length && name.equals(m.name) && Arrays.equals(cells, m.cells) && Arrays.equals(feet, m.feet);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * name.hashCode() + Arrays.hashCode(cells)) + Arrays.hashCode(feet);
    }
}
