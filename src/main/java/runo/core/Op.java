package runo.core;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * One stroke of a rune. It is a pure function of the world plus the draft, so the client can preview it
 * while the mouse moves and the server reaches the very same result on its own.
 *
 * @param a      block the stroke starts on
 * @param b      block it ends on (slope, river and compass); for the moss, how low the land goes that is painted, and {@code amount} how much higher its top is; for the tide, how far to the east the drawing could reach; for the mountain, some way ahead of whoever makes it
 * @param face   side of the block that was grabbed
 * @param amount blocks to pull or push, how high each step of a terrace is, strength of the wind, height of a mountain or of a shape, depth of a river, what the pebble does
 * @param radius brush radius, when there is no selection around {@code a}; how thick a shape is, 0 when it is full
 * @param mode   which of the ways of the rune, for those with many: the {@link Shape.Kind} of the compass
 * @param alt    the rune's second mode; for the plain and the mountain, whether what they raise is {@link #hollow}
 * @param path   the points a trail goes through, or a line or a wall of the compass, from {@code a} to {@code b}; for a river, those between them
 * @param erase  takes back what is drawn under the brush, instead of drawing
 * @param only   paint nothing but this kind of block; for the moss
 * @param mold   how the trail is made, when somebody said how; {@code radius} is then how much wider it is than that, to each side
 * @param line   how it goes from point to point, for what is drawn along a line
 * @param mask   what the moss leaves alone, and which block becomes which
 */
public record Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, int mode, boolean alt,
                 @Nullable BoundingBox selection, List<BlockState> palette, boolean erase, List<BlockPos> path, @Nullable BlockState only,
                 @Nullable Mold mold, Line line, Mask mask) {
    public enum Type { PLAIN, WIND, SLOPE, SPROUT, WELL, MOSS, RIVER, MOUNTAIN, PEBBLE, COMPASS, TRAIL, SEED, RAIN, TIDE }

    /** What the plain does: brings all to one height, or to the nearest of many, so many blocks apart; or to one height, but only what is over it, or only what is under it. */
    public static final int LEVEL = 0, TERRACES = 1, SHAVE = 2, FILL = 3;
    /** What the mountain is: a hill worn by the rain, a range that goes from left to right, a table, a dune the wind made, or a rim around a bowl. */
    public static final int PEAK = 0, RANGE = 1, MESA = 2, DUNE = 3, CRATER = 4;
    /** Ways of the trail: on the ground, over what is between its ends, or through it. */
    public static final int GROUND = 0, BRIDGE = 1, TUNNEL = 2, STEPPED_GROUND = 3, STEPPED_BRIDGE = 4;
    /** A ramp of the land, or one that is paved in half steps. */
    public static final int RAMP = 0, STEPS = 1;
    /** What the seed does: sow, so much of it; or take what grows, alone or with the trees. */
    public static final int THIN = 0, EVEN = 1, THICK = 2, MOW = 3, FELL = 4;
    /** How hard it rains; or, instead of rain, a landslide. */
    public static final int DRIZZLE = 0, SHOWER = 1, STORM = 2, SLIDE = 3;
    /** How the moss lays its mix: here and there, from the foot of the land to its top, from the flat to the cliffs, or here and there in place of one kind of block. */
    public static final int MIXED = 0, BY_HEIGHT = 1, BY_SLOPE = 2, ONLY = 3, FADE = 4;
    /** What the pebble does to the shape under it: wears its corners and fills its hollows, takes a layer off, or puts one on. */
    public static final int POLISH = 0, CARVE = 1, GROW = 2, CHIP = 3;
    /** Way of the sprout: what it pulls out has nothing inside. */
    public static final int HOLLOW = 1;
    public static final int MAX_RADIUS = 48, MAX_AMOUNT = 96, MAX_PATH = 24;

    public Op {
        amount = Mth.clamp(amount, 0, type == Type.MOSS ? 512 : MAX_AMOUNT);
        radius = Mth.clamp(radius, 0, MAX_RADIUS);
        palette = List.copyOf(palette.subList(0, Math.min(palette.size(), Mix.MOST)));
        path = List.copyOf(path.subList(0, Math.min(path.size(), MAX_PATH)));
        if (type != Type.TRAIL || mold != null && mold.isEmpty()) mold = null;
        if (type != Type.MOSS || erase) mask = Mask.NONE;
    }

    public Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, int mode, boolean alt, @Nullable BoundingBox selection, List<BlockState> palette, boolean erase, List<BlockPos> path, @Nullable BlockState only, @Nullable Mold mold, Line line) {
        this(type, a, b, face, amount, radius, mode, alt, selection, palette, erase, path, only, mold, line, Mask.NONE);
    }

    public Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, int mode, boolean alt, @Nullable BoundingBox selection, List<BlockState> palette, boolean erase, List<BlockPos> path, @Nullable BlockState only, @Nullable Mold mold) {
        this(type, a, b, face, amount, radius, mode, alt, selection, palette, erase, path, only, mold, Line.PLAIN);
    }

    public Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, int mode, boolean alt, @Nullable BoundingBox selection, List<BlockState> palette, boolean erase, List<BlockPos> path, @Nullable BlockState only) {
        this(type, a, b, face, amount, radius, mode, alt, selection, palette, erase, path, only, null);
    }

    public Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, int mode, boolean alt, @Nullable BoundingBox selection, List<BlockState> palette, boolean erase) {
        this(type, a, b, face, amount, radius, mode, alt, selection, palette, erase, List.of());
    }

    public Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, int mode, boolean alt, @Nullable BoundingBox selection, List<BlockState> palette, boolean erase, List<BlockPos> path) {
        this(type, a, b, face, amount, radius, mode, alt, selection, palette, erase, path, null);
    }

    public Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, boolean alt, @Nullable BoundingBox selection, List<BlockState> palette) {
        this(type, a, b, face, amount, radius, 0, alt, selection, palette, false);
    }

    /** The other side of a rune: its brush, and only the brush, gives back what was there before the drawing. */
    public static Op eraser(Type type, BlockPos at, Direction face, int radius) {
        return new Op(type, at, at, face, 0, radius, 0, false, null, List.of(), true);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeEnum(type).writeBlockPos(a).writeBlockPos(b).writeEnum(face);
        buf.writeVarInt(amount).writeVarInt(radius).writeVarInt(mode).writeBoolean(alt);
        writeBox(buf, selection);
        buf.writeCollection(palette, (f, s) -> f.writeVarInt(Block.getId(s)));
        buf.writeBoolean(erase);
        buf.writeCollection(path, FriendlyByteBuf::writeBlockPos);
        buf.writeVarInt(only == null ? -1 : Block.getId(only));
        buf.writeNullable(mold, (f, m) -> m.write(f));
        buf.writeVarInt(line.style()).writeVarInt(line.held()).writeVarInt(line.mix()).writeVarInt(line.split());
        mask.write(buf);
    }

    public static Op read(FriendlyByteBuf buf) {
        return new Op(buf.readEnum(Type.class), buf.readBlockPos(), buf.readBlockPos(), buf.readEnum(Direction.class),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), readBox(buf),
                buf.readCollection(n -> new ArrayList<>(Math.min(n, Mix.MOST)), f -> Block.stateById(f.readVarInt())), buf.readBoolean(),
                buf.readCollection(n -> new ArrayList<>(Math.min(n, MAX_PATH)), FriendlyByteBuf::readBlockPos), readKind(buf), buf.readNullable(Mold::read), new Line(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()), Mask.read(buf));
    }

    /** The same stroke of the moss, where that one says. */
    public Op with(Mask m) {
        return new Op(type, a, b, face, amount, radius, mode, alt, selection, palette, erase, path, only, mold, line, m);
    }

    @Nullable
    private static BlockState readKind(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        return id < 0 ? null : Block.stateById(id);
    }

    public static void writeBox(FriendlyByteBuf buf, @Nullable BoundingBox b) {
        buf.writeBoolean(b != null);
        if (b != null) buf.writeBlockPos(new BlockPos(b.minX(), b.minY(), b.minZ())).writeBlockPos(new BlockPos(b.maxX(), b.maxY(), b.maxZ()));
    }

    @Nullable
    public static BoundingBox readBox(FriendlyByteBuf buf) {
        return buf.readBoolean() ? BoundingBox.fromCorners(buf.readBlockPos(), buf.readBlockPos()) : null;
    }

    /** Whether it is drawn along a line, whose points can be taken and moved afterwards. */
    public boolean isLine() {
        return !erase && (type == Type.TRAIL || type == Type.RIVER || type == Type.COMPASS && Shape.Kind.of(mode).strung());
    }

    /** All the points it goes through. */
    public List<BlockPos> points() {
        if (type != Type.RIVER) return path.size() > 1 ? path : List.of(a, b);
        var all = new ArrayList<BlockPos>();
        all.add(a);
        all.addAll(path);
        if (path.isEmpty() || path.get(path.size() - 1).distManhattan(b) > 1) all.add(b);
        return all;
    }

    /** The same line through other points. */
    public Op through(List<BlockPos> points, Line how) {
        var a = points.get(0);
        var b = points.get(points.size() - 1);
        return new Op(type, a, b, face, amount, radius, mode, alt, selection, palette, erase, type == Type.RIVER ? points.subList(1, Math.max(1, points.size() - 1)) : points, only, mold, how);
    }

    private boolean loops() {
        return line.loop() && (isSheet() ? line.split() : points().size()) > 2;
    }

    /** The middle of a line as it will be, {@code {x, height, z}} at each step, and at which of them its points are. */
    public Curve.Run thread(View v) {
        if (type == Type.TRAIL) return walk(v);
        var points = points();
        if (type == Type.COMPASS) {
            var kind = Shape.Kind.of(mode);
            var r = isSheet() ? Loft.lines(chain(), line) : Shape.trace(chain(), kind != Shape.Kind.LINE ? 0 : alt ? -amount : amount, line);
            return new Curve.Run(r.line().stream().map(q -> new double[]{q[0] + a.getX(), q[2] + a.getY(), q[1] + a.getZ()}).toList(), r.at());
        }
        var course = bed();
        var gone = Curve.gone(course.line());
        var high = Curve.pass(java.util.Arrays.stream(course.at()).mapToDouble(i -> gone[i]).toArray(), points.stream().mapToDouble(BlockPos::getY).toArray(), gone, loops() ? gone[gone.length - 1] : 0, true);
        var out = new ArrayList<double[]>();
        for (int i = 0; i < gone.length; i++) out.add(new double[]{course.line().get(i)[0], high[i], course.line().get(i)[1]});
        return new Curve.Run(out, course.at());
    }

    /** The points of a line of the compass, told from the first one. */
    private List<double[]> chain() {
        return points().stream().map(p -> new double[]{p.getX() - a.getX(), p.getZ() - a.getZ(), p.getY() - a.getY()}).toList();
    }

    /** The second mode of sprout and well: not what the brush covers, but the whole face, everything flush with the block that was grabbed. */
    public boolean whole() {
        return alt && (type == Type.SPROUT || type == Type.WELL);
    }

    /** Whether what it raises is only a skin, with nothing inside: see {@link Husk}. */
    public boolean hollow() {
        return !erase && switch (type) {
            case PLAIN, MOUNTAIN -> alt;
            case SPROUT -> mode == HOLLOW;
            default -> false;
        };
    }

    /** Inside the selection the whole selection is worked; anywhere else, the brush. */
    public boolean usesSelection() {
        return selection != null && a.getX() >= selection.minX() && a.getX() <= selection.maxX()
                && a.getZ() >= selection.minZ() && a.getZ() <= selection.maxZ();
    }

    // ---- taking back

    private void rub(View v, BlockMap out) {
        var drawn = v.over();
        if (drawn == null || drawn.isEmpty()) return;
        var gone = new LongOpenHashSet();
        if ((type == Type.SPROUT || type == Type.WELL) && face.getAxis() != Direction.Axis.Y) {
            // What was pulled out of a wall, or pushed into it, goes along the way it came.
            for (int i = -radius; i <= radius; i++)
                for (int y = -radius; y <= radius; y++) {
                    var p = a.relative(face.getClockWise(), i).above(y);
                    for (var q = p; drawn.cells.containsKey(q.asLong()); q = q.relative(face.getOpposite())) gone.add(q.asLong());
                    for (var q = p.relative(face); drawn.cells.containsKey(q.asLong()); q = q.relative(face)) gone.add(q.asLong());
                }
        } else for (var it = drawn.cells.keySet().iterator(); it.hasNext(); ) {
            long k = it.nextLong();
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            // What was sown goes and what was cut stands again, while the ground under it stays as it was drawn.
            if (type == Type.SEED && !Plants.isPlant(drawn.get(k)) && !(drawn.get(k) == BlockMap.AIR && Terrain.isGrowth(v.real(x, y, z)))) continue;
            // These work with a ball, on any side of a shape; everything else shapes whole columns, and half a column would be left hanging.
            if (type == Type.MOSS || type == Type.PEBBLE || type == Type.COMPASS ? inBall(a, x, y, z) : inBrush(x, z)) gone.add(k);
        }
        if (type == Type.SEED) stand(v, drawn, gone);
        if (type == Type.TIDE) { // water goes as it came, all of it that hangs together: half a lake would run into the other half
            gone.removeIf((long k) -> !Tide.drawn(v, drawn, k));
            var next = new it.unimi.dsi.fastutil.longs.LongArrayList(gone);
            while (!next.isEmpty()) {
                long k = next.removeLong(next.size() - 1);
                for (var d : Direction.values()) {
                    long n = BlockPos.offset(k, d);
                    if (Tide.drawn(v, drawn, n) && gone.add(n)) next.add(n);
                }
            }
        }
        for (var it = gone.iterator(); it.hasNext(); ) {
            long k = it.nextLong();
            var was = v.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
            out.put(k, was, false);
            if (was.canOcclude()) continue;
            // What was buried beside it will be seen now, and can no longer be just any block.
            for (var d : Direction.values()) {
                long n = BlockPos.offset(k, d);
                if (drawn.loose.contains(n) && !gone.contains(n)) out.put(n, drawn.get(n), false);
            }
        }
    }

    /** A tree stands again as it was felled: whole, whichever part of its trunk was touched, and not only what is under the brush. */
    private static void stand(View v, BlockMap drawn, LongOpenHashSet gone) {
        var real = v.bare();
        var trees = new BlockMap();
        for (long k : gone.toLongArray()) {
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            if (!real.get(x, y, z).is(BlockTags.LOGS) || trees.cells.containsKey(k)) continue;
            while (real.get(x, y - 1, z).is(BlockTags.LOGS)) y--;
            Terrain.fell(real, trees, x, y, z, false);
        }
        for (long k : trees.cells.keySet()) if (drawn.get(k) == BlockMap.AIR) gone.add(k);
    }

    // ---- shaping

    /** A patch of columns with a margin around it, so edges know their neighbours. */
    private static final class Patch {
        final int x0, z0, w, d;
        final int[] old;
        final double[] now;
        final boolean[] in;

        Patch(View v, int minX, int minZ, int maxX, int maxZ, int margin, int ref) {
            x0 = minX - margin;
            z0 = minZ - margin;
            w = maxX - minX + 1 + 2 * margin;
            d = maxZ - minZ + 1 + 2 * margin;
            old = new int[w * d];
            now = new double[w * d];
            in = new boolean[w * d];
            for (int i = 0; i < old.length; i++) {
                old[i] = Terrain.surface(v, x0 + i % w, z0 + i / w, ref);
                now[i] = old[i] == Terrain.NONE ? Double.NaN : old[i];
            }
        }

        int x(int i) { return x0 + i % w; }

        int z(int i) { return z0 + i / w; }
    }

    public BlockMap apply(View v) {
        return apply(v, null);
    }

    /** With {@code spared}, also what the moss has under it and leaves as it is. */
    public BlockMap apply(View v, @Nullable LongOpenHashSet spared) {
        var out = new BlockMap();
        if (erase) {
            rub(v, out);
            return out;
        }
        switch (type) {
            case MOSS -> paint(v, out, new Coat(v, mask, spared));
            case SPROUT, WELL -> pull(v, out);
            case RIVER -> river(v, out);
            case PEBBLE -> sculpt(v, out);
            case COMPASS -> build(v, out);
            case TRAIL -> trail(v, out);
            case SEED -> {
                if (mode >= MOW) reap(v, out);
                else sow(v, out);
            }
            case RAIN -> rain(v, out);
            case TIDE -> tide(v).draw(v, out);
            default -> land(v, out);
        }
        return out;
    }

    private BoundingBox reach() {
        if (usesSelection()) return selection;
        if (type == Type.SLOPE)
            return new BoundingBox(Math.min(a.getX(), b.getX()) - radius, 0, Math.min(a.getZ(), b.getZ()) - radius,
                    Math.max(a.getX(), b.getX()) + radius, 0, Math.max(a.getZ(), b.getZ()) + radius);
        return new BoundingBox(a.getX() - radius, 0, a.getZ() - radius, a.getX() + radius, 0, a.getZ() + radius);
    }

    private boolean inBrush(int x, int z) {
        double dx = x - a.getX(), dz = z - a.getZ();
        return dx * dx + dz * dz <= (radius + 0.5) * (radius + 0.5);
    }

    private boolean inBall(BlockPos c, int x, int y, int z) {
        double dx = x - c.getX(), dy = y - c.getY(), dz = z - c.getZ();
        return dx * dx + dy * dy + dz * dz <= (radius + 0.5) * (radius + 0.5);
    }

    private void land(View v, BlockMap out) {
        var r = reach();
        var p = new Patch(v, r.minX(), r.minZ(), r.maxX(), r.maxZ(), type == Type.WIND ? 3 : 1, a.getY());
        boolean sel = usesSelection();
        int from = Terrain.surface(v, a.getX(), a.getZ(), a.getY()), to = type == Type.SLOPE ? Terrain.surface(v, b.getX(), b.getZ(), b.getY()) : 0;
        if (from == Terrain.NONE || to == Terrain.NONE) return;
        double[] soft = p.now;
        if (type == Type.WIND) soft = HeightMath.blow(soft, p.w, p.d, amount);
        long seed = a.asLong() * 31 + radius;
        for (int i = 0; i < p.now.length; i++) {
            int x = p.x(i), z = p.z(i);
            if (p.old[i] == Terrain.NONE || x < r.minX() || x > r.maxX() || z < r.minZ() || z > r.maxZ()) continue;
            switch (type) {
                case PLAIN -> {
                    if (!sel && !inBrush(x, z) || mode == SHAVE && p.old[i] <= a.getY() || mode == FILL && p.old[i] >= a.getY()) continue;
                    p.now[i] = mode == TERRACES ? a.getY() + step(p, i, a.getY(), Math.max(1, amount)) : a.getY();
                }
                case WIND -> {
                    if (!sel && !inBrush(x, z)) continue;
                    double k = sel ? 1 : HeightMath.falloff(Math.hypot(x - a.getX(), z - a.getZ()), radius);
                    p.now[i] = Mth.lerp(Math.sqrt(k), p.old[i], soft[i]);
                }
                case SLOPE -> {
                    double t = HeightMath.along(a.getX(), a.getZ(), b.getX(), b.getZ(), x, z);
                    double off = Math.hypot(x - Mth.lerp(t, a.getX(), b.getX()), z - Mth.lerp(t, a.getZ(), b.getZ()));
                    if (!sel && off > radius + 0.5) continue;
                    p.now[i] = Mth.lerp(t, from, to);
                }
                case MOUNTAIN -> {
                    p.now[i] = p.old[i] + heap(x - a.getX(), z - a.getZ(), sel ? Math.min(r.getXSpan(), r.getZSpan()) / 2.0 : radius, seed);
                }
                default -> { }
            }
            p.in[i] = true;
        }
        var of = type == Type.SLOPE && mode == STEPS ? paving(stuff(v), true) : null;
        if (of != null) {
            tread(v, out, p, p.now.clone(), p.in, of, null, null);
            return;
        }
        settle(v, out, p, type == Type.MOUNTAIN && mode != DUNE);
    }

    /** How it is paved with those, in half steps or with a slab or stairs among them. Null when it is of whole blocks alone. */
    @Nullable
    private Paving paving(List<BlockState> of, boolean stepped) {
        var p = Paving.of(of, stepped, line.mix() > 0);
        return p == null && stepped && palette.isEmpty() ? Paving.of(List.of(Blocks.COBBLESTONE.defaultBlockState()), true, false) : p;
    }

    /**
     * Brings the land to those heights and paves it: whole blocks, slabs where it is half a block higher, and stairs where a slab is not enough.
     *
     * @param part how far along the way each column is, from 0 to 1; and {@code way} where it goes there
     */
    private void tread(View v, BlockMap out, Patch p, double[] high, boolean[] on, Paving of, @Nullable double[] part, @Nullable Direction[] way) {
        var f = new Steps.Floor(high, on, p.w, of.halves(), of.steep(), way);
        for (int i = 0; i < high.length; i++) if (on[i]) p.now[i] = f.ground(i);
        settle(v, out, p, false);
        for (int i = 0; i < high.length; i++) {
            if (!on[i] || p.old[i] == Terrain.NONE) continue;
            int x = p.x(i), z = p.z(i), y = f.at[i], low = f.ground(i);
            double at = part == null ? 0 : part[i];
            if (low < v.minY() || y > v.maxY()) continue;
            if (low == p.old[i]) Terrain.clearGrowth(v, out, x, low, z);
            if (low < y) { // nobody sees what is under it: earth will do, but it has to be a whole block
                var g = v.get(x, low, z);
                long k = BlockPos.asLong(x, low, z);
                if (Terrain.isGround(g) && Block.isShapeFullBlock(g.getCollisionShape(v.level, BlockPos.of(k)))) out.remove(k);
                else if (out.get(k) == null) out.put(k, pick(of.under(), at, x, low, z), false);
                else out.put(k, Terrain.under(out.get(k)), false);
            }
            for (int r = f.before[i] + 1; r < y; r++) out.put(x, r, z, pick(of.under(), at, x, r, z), false);
            piece(out, of, at, f, i, x, y, z);
        }
        turn(v, out, p, f);
    }

    /** What one walks on, in the topmost place of a column. */
    private void piece(BlockMap out, Paving of, double part, Steps.Floor f, int i, int x, int y, int z) {
        var up = f.rise[i];
        out.put(x, y, z, f.half[i] ? pick(of.half(), part, x, y, z) : up == null ? pick(of.level(), part, x, y, z)
                : of.stairs().isEmpty() ? pick(of.under(), part, x, y, z) : pick(of.stairs(), part, x, y, z).setValue(net.minecraft.world.level.block.StairBlock.FACING, up), false);
    }

    /** Stairs beside others turn a corner, as they will once they are there. */
    private static void turn(View v, BlockMap out, Patch p, Steps.Floor f) {
        var stairs = new it.unimi.dsi.fastutil.longs.LongArrayList();
        for (int i = 0; i < f.rise.length; i++) if (f.rise[i] != null) stairs.add(BlockPos.asLong(p.x(i), f.at[i], p.z(i)));
        if (!stairs.isEmpty()) Joints.fit(v.level, q -> {
            var s = out.get(q.asLong());
            return s != null ? s : v.get(q);
        }, out, stairs);
    }

    /** What the mountain adds at a place, counted from its middle. */
    private double heap(int dx, int dz, double wide, long seed) {
        double ax = b.getX() - a.getX(), az = b.getZ() - a.getZ(), l = Math.hypot(ax, az);
        ax = l == 0 ? 0 : ax / l;
        az = l == 0 ? -1 : az / l;
        double ahead = dx * ax + dz * az, right = dz * ax - dx * az;
        return switch (mode) {
            case RANGE -> HeightMath.range(ahead, right, wide, Math.max(2, wide * 0.45), amount, seed);
            case MESA -> HeightMath.mesa(ahead, right, wide, amount, seed);
            case DUNE -> HeightMath.dune(ahead, right, wide, amount);
            case CRATER -> HeightMath.crater(ahead, right, wide, amount, seed);
            default -> HeightMath.mountain(dx, dz, wide, amount, seed);
        };
    }

    /** Which step a column belongs to, above or below the one all of them are counted from. It goes by what is around it too, or every loose block would dent the edge. */
    private static int step(Patch p, int i, int from, int high) {
        double sum = 0;
        int n = 0;
        for (int dz = -1; dz <= 1; dz++)
            for (int dx = -1; dx <= 1; dx++) {
                int k = i + dz * p.w + dx;
                if (k < 0 || k >= p.old.length || p.old[k] == Terrain.NONE) continue;
                sum += p.old[k];
                n++;
            }
        return (int) Math.floor((sum / n - from) / high + 0.5) * high;
    }

    /** Where the water would stand, or what of it would go. */
    public Tide tide(View v) {
        return Tide.of(v, a, amount, Mth.clamp(b.getX() - a.getX() + 1, 4, 256), Math.max(1, radius), usesSelection() ? selection : null);
    }

    /** How many times over the water runs at each touch of the rain. */
    private static final int[] RUNS = {3, 7, 14};

    /** It falls under the brush and runs on from there; a selection is a wall it does not pass. Earth only changes place, so what goes is as much as what comes. */
    private void rain(View v, BlockMap out) {
        var r = reach();
        boolean sel = usesSelection();
        int beyond = sel ? 1 : 4 + radius * 3 / 4;
        var p = new Patch(v, r.minX(), r.minZ(), r.maxX(), r.maxZ(), beyond, a.getY());
        double[] gives = new double[p.now.length], wet = new double[p.now.length];
        for (int i = 0; i < wet.length; i++) {
            if (p.old[i] == Terrain.NONE) continue;
            int x = p.x(i), z = p.z(i);
            double in = radius + 0.5 - Math.hypot(x - a.getX(), z - a.getZ());
            boolean fence = sel && (x < r.minX() || x > r.maxX() || z < r.minZ() || z > r.maxZ());
            wet[i] = fence ? 0 : sel || in >= 0 ? 1 : Math.max(0, 1 + in / beyond);
            var top = v.get(x, p.old[i], z);
            if (fence || !top.is(Terrain.NATURAL)) continue; // what somebody built is not worn, and nothing is left on it
            gives[i] = (top.requiresCorrectToolForDrops() ? 0.45 : 1) * (sel ? 1 : in < 0 ? 0.25 * wet[i] : Math.min(1, 0.15 + 2 * in / (radius + 1)));
        }
        int how = Mth.clamp(mode, DRIZZLE, SLIDE);
        // Over a large place each touch does less, or the game would stop to think.
        double share = Math.min(1, 3000.0 / wet.length);
        int[] change = how == SLIDE ? Erosion.slide(p.now, gives, wet, p.w, p.d, 2) : Erosion.rain(p.now, gives, wet, p.w, p.d, p.x0, p.z0, Math.max(1, (int) Math.round(RUNS[how] * share)));
        for (int i = 0; i < change.length; i++) {
            if (change[i] == 0) continue;
            p.now[i] += change[i];
            p.in[i] = true;
        }
        settle(v, out, p, false);
        rubble(v, out);
    }

    /** What lies at the foot is what came from above: where rock was cut there is rock under the earth. And a gully that is down to the rock shows it. */
    private static void rubble(View v, BlockMap out) {
        out.cells.long2ObjectEntrySet().removeIf(e -> e.getValue().is(Terrain.TOPSOIL) && v.get(BlockPos.of(e.getLongKey())).requiresCorrectToolForDrops());
        out.loose.clear();
        var drawn = v.over();
        int any = 0; // what was drawn before as "any block will do" gives nothing one could name: as many of those are put again
        var left = new java.util.HashMap<net.minecraft.world.item.Item, Integer>();
        var top = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        for (var e : out.cells.long2ObjectEntrySet()) {
            var at = BlockPos.of(e.getLongKey());
            var was = v.get(at);
            if (drawn != null && drawn.loose.contains(e.getLongKey())) any++;
            else if (Terrain.isGround(was)) left.merge(Cost.dug(was), 1, Integer::sum);
            if (e.getValue().isAir()) continue;
            left.merge(Cost.dug(e.getValue()), -1, Integer::sum);
            top.merge(BlockPos.asLong(at.getX(), 0, at.getZ()), at.getY(), Math::max);
        }
        var rest = new java.util.ArrayList<BlockState>();
        for (var e : left.entrySet()) {
            var s = Cost.laid(e.getKey());
            if (s.is(Terrain.NATURAL)) for (int i = 0; i < e.getValue(); i++) rest.add(s);
        }
        if (rest.isEmpty() && any == 0) return;
        rest.sort(java.util.Comparator.comparing(s -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock())));
        // The deepest first, so that it is still earth on top for as long as there is any.
        var cells = out.cells.long2ObjectEntrySet().stream().filter(e -> !e.getValue().isAir()).map(e -> e.getLongKey())
                .sorted(java.util.Comparator.<Long>comparingInt(k -> BlockPos.getY(k) - top.get(BlockPos.asLong(BlockPos.getX(k), 0, BlockPos.getZ(k)))).thenComparing(k -> k)).toList();
        int used = 0;
        for (long k : cells) {
            var want = Cost.dug(out.get(k));
            if (left.getOrDefault(want, 0) >= 0 || used == rest.size() && any == 0) continue;
            left.merge(want, 1, Integer::sum);
            if (used < rest.size()) out.put(k, rest.get(used++), false);
            else {
                out.put(k, out.get(k), true);
                any--;
            }
        }
    }

    /** Turns new heights into block changes, keeping the skin of the ground on top. */
    private static void settle(View v, BlockMap out, Patch p, boolean rocky) {
        int[] h = new int[p.now.length];
        for (int i = 0; i < h.length; i++)
            h[i] = p.old[i] == Terrain.NONE ? Terrain.NONE : p.in[i] ? Mth.clamp((int) Math.round(p.now[i]), v.minY(), v.maxY()) : p.old[i];
        // Before anything is put: a tree goes whole, and its leaves are over columns that are not its own.
        for (int i = 0; i < h.length; i++) if (p.in[i] && h[i] != p.old[i]) Terrain.clearGrowth(v, out, p.x(i), p.old[i], p.z(i));
        for (int i = 0; i < h.length; i++) {
            if (!p.in[i] || h[i] == p.old[i]) continue;
            int x = p.x(i), z = p.z(i), old = p.old[i], now = h[i], low = now;
            for (int n : new int[]{i - 1, i + 1, i - p.w, i + p.w}) if (n >= 0 && n < h.length && h[n] != Terrain.NONE) low = Math.min(low, h[n]);
            column(v, out, x, z, old, now, low, rocky && now - low >= 3);
        }
    }

    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    private static void column(View v, BlockMap out, int x, int z, int old, int now, int lowestNeighbour, boolean bare) {
        var top = Terrain.clean(v.get(x, old, z));
        if (now < old) {
            for (int y = now + 1; y <= old; y++) out.put(x, y, z, BlockMap.AIR, false);
            var kept = v.get(x, now, z);
            if (top.is(Terrain.TOPSOIL) && !kept.is(top.getBlock()) && kept.is(Terrain.NATURAL)) out.put(x, now, z, top, false);
            return;
        }
        var under = Terrain.under(top);
        for (int y = old + 1; y <= now; y++) {
            boolean hidden = y <= lowestNeighbour && y < now;
            var s = bare && y > now - 4 ? STONE : y == now ? top : under.is(Blocks.DIRT) && now - y > 3 ? STONE : under;
            out.put(x, y, z, s, hidden);
        }
        // The old skin is buried now: grass under a block turns to dirt by itself, so it costs nothing.
    }

    // ---- sprout and well

    private void pull(View v, BlockMap out) {
        int n = Math.max(0, amount);
        if (n == 0) return;
        var start = v.get(a);
        if (face == Direction.UP && start.is(Terrain.NATURAL)) {
            LongOpenHashSet level = null;
            var r = reach();
            if (whole()) {
                var flat = wall(v);
                if (flat.isEmpty()) return;
                level = new LongOpenHashSet(flat.stream().mapToLong(BlockPos::asLong).toArray());
                r = BoundingBox.encapsulatingPositions(flat).orElseThrow();
            }
            var p = new Patch(v, r.minX(), r.minZ(), r.maxX(), r.maxZ(), 1, a.getY());
            for (int i = 0; i < p.now.length; i++) {
                int x = p.x(i), z = p.z(i);
                if (p.old[i] == Terrain.NONE || x < r.minX() || x > r.maxX() || z < r.minZ() || z > r.maxZ()) continue;
                if (level != null ? !level.contains(BlockPos.asLong(x, a.getY(), z)) : !usesSelection() && !inBrush(x, z)) continue;
                p.now[i] = p.old[i] + (type == Type.SPROUT ? n : -n);
                p.in[i] = true;
            }
            settle(v, out, p, false);
            return;
        }
        for (var p : wall(v)) {
            var s = v.get(p);
            for (int i = 1; i <= n; i++) {
                var q = type == Type.SPROUT ? p.relative(face, i) : p.relative(face, 1 - i);
                var there = v.get(q);
                if (type == Type.SPROUT ? !Terrain.isOpen(there) : there.isAir()) break;
                out.put(q.asLong(), type == Type.SPROUT ? s : BlockMap.AIR, false);
            }
        }
    }

    /** The flat patch of exposed blocks around the grabbed one, on the plane of its face: what sprout and well move. */
    public List<BlockPos> wall(View v) {
        var found = new ArrayList<BlockPos>();
        var seen = new java.util.HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(a);
        seen.add(a);
        boolean sel = selection != null && selection.isInside(a), wild = v.get(a).is(Terrain.NATURAL);
        while (!queue.isEmpty() && found.size() < 16_384) {
            var p = queue.poll();
            var s = v.get(p);
            if (!Terrain.isGround(s) || !Terrain.isOpen(v.get(p.relative(face)))) continue;
            if (whole() && s.is(Terrain.NATURAL) != wild) continue; // the face of a house ends where the hill beside it begins
            found.add(p);
            for (var d : Direction.values()) {
                if (d.getAxis() == face.getAxis()) continue;
                var q = p.relative(d);
                boolean inside = sel ? selection.isInside(q) : Math.max(Math.abs(q.getX() - a.getX()), Math.max(Math.abs(q.getY() - a.getY()), Math.abs(q.getZ() - a.getZ()))) <= radius;
                if (inside && v.loaded(q.getX(), q.getZ()) && seen.add(q)) queue.add(q);
            }
        }
        return found;
    }

    // ---- moss

    /** Whether it draws what the other one does: in an area that is marked, the moss does the same from wherever it is begun. */
    public boolean same(@Nullable Op o) {
        if (equals(o)) return true;
        if (o == null || type != Type.MOSS || o.type != type || mode == FADE || selection == null || !selection.equals(o.selection) || !selection.isInside(a) || !selection.isInside(o.a)) return false;
        return new Op(type, o.a, mode == BY_HEIGHT ? new BlockPos(o.b.getX(), b.getY(), o.b.getZ()) : o.b, o.face, amount, o.radius, mode, alt, selection, palette, erase, path, only, mold, line, mask).equals(o);
    }

    private void paint(View v, BlockMap out, Coat coat) {
        if (palette.isEmpty() && !mask.pairs().on()) return;
        if (mode == FADE) {
            fade(v, out, coat);
            return;
        }
        boolean sel = selection != null && selection.isInside(a);
        var r = sel ? selection : new BoundingBox(a.getX() - radius, a.getY() - radius, a.getZ() - radius, a.getX() + radius, a.getY() + radius, a.getZ() + radius);
        var land = mode == BY_SLOPE ? new Patch(v, r.minX(), r.minZ(), r.maxX(), r.maxZ(), 2, a.getY()) : null;
        for (int x = r.minX(); x <= r.maxX(); x++)
            for (int z = r.minZ(); z <= r.maxZ(); z++) {
                if (!v.loaded(x, z)) continue;
                int i = land == null ? 0 : (z - land.z0) * land.w + x - land.x0;
                double steep = land == null ? 0 : steep(land, i);
                for (int y = Math.max(r.minY(), v.minY()); y <= Math.min(r.maxY(), v.maxY()); y++) {
                    if (!sel && !inBall(a, x, y, z)) continue;
                    var s = v.get(x, y, z);
                    if (!coat.sees(s) || only != null && s.getBlock() != only.getBlock() || !exposed(v, x, y, z) || !coat.takes(x, y, z)) continue;
                    var pick = coat.own(x, y, z);
                    if (pick == null && palette.isEmpty()) continue;
                    if (pick == null) pick = mode == BY_HEIGHT || mode == BY_SLOPE ? palette.get(band(x, y, z, land != null && y < land.old[i] ? 90 : steep)) : mixed(palette, x, y, z);
                    coat.put(v, out, x, y, z, pick);
                }
            }
    }

    /**
     * From the first block of the mix to the last, on the way from one place to the other: what is as near to it as the brush is wide, or all that is marked.
     * On the land it goes by columns, over bumps and down cliffs; and where it climbs more than it goes ahead, as up a wall, by what is near.
     */
    private void fade(View v, BlockMap out, Coat coat) {
        double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), dz = b.getZ() - a.getZ(), all = dx * dx + dy * dy + dz * dz, wide = radius + 0.5;
        if (all == 0) return;
        boolean sel = selection != null && selection.isInside(a), wall = Math.abs(dy) > Math.hypot(dx, dz);
        var r = sel ? selection : new BoundingBox(Math.min(a.getX(), b.getX()) - radius, Math.min(a.getY(), b.getY()) - radius, Math.min(a.getZ(), b.getZ()) - radius,
                Math.max(a.getX(), b.getX()) + radius, Math.max(a.getY(), b.getY()) + radius, Math.max(a.getZ(), b.getZ()) + radius);
        for (int x = r.minX(); x <= r.maxX(); x++)
            for (int z = r.minZ(); z <= r.maxZ(); z++) {
                if (!v.loaded(x, z)) continue;
                if (sel || wall) {
                    for (int y = Math.max(r.minY(), v.minY()); y <= Math.min(r.maxY(), v.maxY()); y++) {
                        double t = Mth.clamp(((x - a.getX()) * dx + (y - a.getY()) * dy + (z - a.getZ()) * dz) / all, 0, 1);
                        if (!sel && Curve.far(new double[]{x, y, z}, new double[]{a.getX() + t * dx, a.getY() + t * dy, a.getZ() + t * dz}) > wide) continue;
                        if (coat.sees(v.get(x, y, z)) && exposed(v, x, y, z)) shade(v, out, coat, t, x, y, z);
                    }
                    continue;
                }
                double near = HeightMath.along(a.getX(), a.getZ(), b.getX(), b.getZ(), x, z);
                if (Math.hypot(x - a.getX() - near * dx, z - a.getZ() - near * dz) > wide) continue;
                int y = Terrain.surface(v, x, z, (int) Math.round(a.getY() + near * dy));
                if (y == Terrain.NONE) continue;
                for (; y >= r.minY() && Terrain.isGround(v.get(x, y, z)) && exposed(v, x, y, z); y--)
                    shade(v, out, coat, Mth.clamp(((x - a.getX()) * dx + (y - a.getY()) * dy + (z - a.getZ()) * dz) / all, 0, 1), x, y, z);
            }
    }

    private void shade(View v, BlockMap out, Coat coat, double part, int x, int y, int z) {
        if (!coat.takes(x, y, z)) return;
        var own = coat.own(x, y, z);
        if (own != null || !palette.isEmpty()) coat.put(v, out, x, y, z, own != null ? own : Blend.pick(palette, part, amount, x, y, z));
    }

    /** In degrees, over a few blocks: a step of one is no cliff. */
    private static double steep(Patch p, int i) {
        int h = p.old[i];
        if (h == Terrain.NONE) return 90;
        int w = p.old[i - 2], e = p.old[i + 2], n = p.old[i - 2 * p.w], s = p.old[i + 2 * p.w];
        return Math.toDegrees(Math.atan(Math.hypot((e == Terrain.NONE ? h : e) - (w == Terrain.NONE ? h : w), (s == Terrain.NONE ? h : s) - (n == Terrain.NONE ? h : n)) / 4));
    }

    /** Which block of the mix lies at that height, or on so steep a slope. Where two of them meet, the edge is ragged. */
    private int band(int x, int y, int z, double steep) {
        int n = palette.size();
        double rag = HeightMath.noise(x * 0.31, z * 0.31, 1213) * 0.6 + HeightMath.noise(x * 0.83 + y * 0.3, z * 0.83, 3187) * 0.4 - 0.5, at;
        if (mode == BY_HEIGHT) {
            double thick = Math.max(1, (amount + 1.0) / n);
            at = (y + 0.5 - b.getY()) / thick + rag * Math.min(1.1, 7 / thick);
        } else at = (steep - 10) / 48 * n + rag * 0.8;
        return Mth.clamp((int) Math.floor(at), 0, n - 1);
    }

    /** The place in the mix of the block that belongs there, or -1 when that is left to chance. */
    public int band(View v, BlockPos at) {
        if (mode != BY_HEIGHT && mode != BY_SLOPE || palette.isEmpty()) return -1;
        var p = new Patch(v, at.getX(), at.getZ(), at.getX(), at.getZ(), 2, at.getY());
        int i = 2 * p.w + 2;
        return band(at.getX(), at.getY(), at.getZ(), at.getY() < p.old[i] ? 90 : steep(p, i));
    }

    /** How steep it is there. */
    public static int steep(View v, BlockPos at) {
        var p = new Patch(v, at.getX(), at.getZ(), at.getX(), at.getZ(), 2, at.getY());
        int i = 2 * p.w + 2;
        return at.getY() < p.old[i] ? 90 : (int) Math.round(steep(p, i));
    }

    /** From where to where the land goes: all of the selection, or the hill that is pointed at, from its foot to its top. */
    public static int[] range(View v, BlockPos at, @Nullable BoundingBox of) {
        if (of == null || !of.isInside(at)) return new int[]{climb(v, at, -1), climb(v, at, 1)};
        int low = at.getY(), high = low;
        for (int x = of.minX(); x <= of.maxX(); x++)
            for (int z = of.minZ(); z <= of.maxZ(); z++) {
                int y = Terrain.surface(v, x, z, at.getY());
                if (y < of.minY() || y > of.maxY()) continue;
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        return new int[]{low, high};
    }

    /** Goes up, or down, to whatever is highest or lowest a few steps away, until there is nothing more: over a bump, and not over a whole plain. */
    private static int climb(View v, BlockPos at, int way) {
        int x = at.getX(), y = at.getY(), z = at.getZ(), step = 6;
        for (int n = 0; n < 32; n++) {
            int bx = x, by = y, bz = z;
            for (int i = -step; i <= step; i++)
                for (int k = -step; k <= step; k++) {
                    int h = Terrain.surface(v, x + i, z + k, y);
                    if (h == Terrain.NONE || (h - by) * way <= 0 || i * i + k * k > step * step) continue;
                    bx = x + i;
                    by = h;
                    bz = z + k;
                }
            if (by == y) break;
            x = bx;
            y = by;
            z = bz;
        }
        return y;
    }

    /** Which of the blocks of a mix goes there: always the same one for the same place, and the same ones close together. */
    private static <S> S mixed(List<S> of, int x, int y, int z) {
        return of.get((int) (HeightMath.noise(x * 0.71 + y * 0.37, z * 0.71 - y * 0.29, 977) * 7919) % of.size());
    }

    /** Whether both of the lines are there that a sheet goes between: then the points from {@link Line#split} on are of the second. */
    public boolean isSheet() {
        return type == Type.COMPASS && Shape.Kind.of(mode) == Shape.Kind.SHEET && line.split() > 0 && line.split() < path.size();
    }

    /** The same along a line: when it goes from one of them to the next, it is how far along it is that says which. Around a loop it goes there and comes back. */
    private <S> S pick(List<S> of, double part, int x, int y, int z) {
        return line.mix() == 0 ? mixed(of, x, y, z) : Blend.pick(of, loops() && !isSheet() ? 1 - Math.abs(2 * part - 1) : part, line.mix(), x, y, z);
    }

    public static boolean exposed(View v, int x, int y, int z) {
        for (var d : Direction.values()) if (!v.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()).canOcclude()) return true;
        return false;
    }

    // ---- seed

    /** Of a hundred places, how many have something growing; and how far one tree is from the next. */
    private static final double[] SOWN = {0.09, 0.24, 0.55};
    private static final int[] APART = {11, 8, 6};

    /** Only where the ground is bare and would take it. A place always gets the same plant, so passing twice is the same as once. */
    private void sow(View v, BlockMap out) {
        var all = palette.isEmpty() ? Plants.MEADOW : palette;
        var trees = all.stream().filter(Plants::isTree).toList();
        var low = all.stream().filter(s -> !Plants.isTree(s)).toList();
        int how = Mth.clamp(mode, 0, SOWN.length - 1), apart = APART[how];
        var r = reach();
        for (int x = r.minX(); x <= r.maxX(); x++)
            for (int z = r.minZ(); z <= r.maxZ(); z++) {
                if (!usesSelection() && !inBrush(x, z)) continue;
                if (!trees.isEmpty()) {
                    int cx = Math.floorDiv(x, apart), cz = Math.floorDiv(z, apart);
                    // One place in each square, away from its edges, or two of them could end up side by side.
                    int tx = cx * apart + 1 + (int) (HeightMath.noise(cx, cz, 41) * (apart - 2)), tz = cz * apart + 1 + (int) (HeightMath.noise(cx, cz, 43) * (apart - 2));
                    if (x == tx && z == tz) {
                        var tree = Plants.of(trees, x * 3, z * 3);
                        boolean big = tree.is(Blocks.DARK_OAK_SAPLING); // the one that only grows in fours
                        if (!big || root(v, x + 1, z, tree) != Terrain.NONE && root(v, x, z + 1, tree) != Terrain.NONE && root(v, x + 1, z + 1, tree) != Terrain.NONE)
                            for (int i = 0; i < (big ? 4 : 1); i++) plant(v, out, x + i % 2, z + i / 2, tree);
                        continue;
                    }
                }
                if (low.isEmpty() || HeightMath.noise(x, z, 401) >= SOWN[how] * (0.35 + 1.3 * HeightMath.noise(x * 0.13, z * 0.13, 733))) continue;
                plant(v, out, x, z, Plants.of(low, x, z));
            }
    }

    /** Takes what grows on the ground: with plants chosen only those, or all of it and the trees. */
    private void reap(View v, BlockMap out) {
        var r = reach();
        for (int x = r.minX(); x <= r.maxX(); x++)
            for (int z = r.minZ(); z <= r.maxZ(); z++) {
                if (!usesSelection() && !inBrush(x, z)) continue;
                int y = Terrain.surface(v, x, z, a.getY());
                if (y == Terrain.NONE) continue;
                if (mode == FELL && v.get(x, ++y, z).is(BlockTags.LOGS)) {
                    if (!out.cells.containsKey(BlockPos.asLong(x, y, z))) Terrain.fell(v, out, x, y, z, true);
                    continue;
                }
                for (y = mode == FELL ? y : y + 1; y <= v.maxY() && cuts(v.get(x, y, z)); y++) out.put(x, y, z, BlockMap.AIR, false);
            }
    }

    private boolean cuts(BlockState s) {
        return Plants.isWild(s) && (mode == FELL || palette.isEmpty() || palette.stream().anyMatch(p -> s.is(p.getBlock())));
    }

    /** Height of the ground where that plant would grow, or none. */
    private int root(View v, int x, int z, BlockState s) {
        int y = Terrain.surface(v, x, z, a.getY());
        return y == Terrain.NONE || y >= v.maxY() || !v.get(x, y + 1, z).isAir() || !Plants.suits(s, v.get(x, y, z)) ? Terrain.NONE : y;
    }

    private void plant(View v, BlockMap out, int x, int z, BlockState s) {
        int y = root(v, x, z, s);
        if (y == Terrain.NONE || out.get(BlockPos.asLong(x, y + 1, z)) != null) return;
        boolean tall = s.hasProperty(DoublePlantBlock.HALF);
        if (tall && !v.get(x, y + 2, z).isAir()) return;
        out.put(x, y + 1, z, s, false);
        if (tall) out.put(x, y + 2, z, s.setValue(DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), false);
    }

    // ---- compass

    /** How far down a wall goes to look for the ground it stands on. */
    private static final int FOOT = 24;

    /** What a shape is made of: the blocks that were chosen, or else the one it was begun on. */
    public List<BlockState> stuff(View v) {
        if (mold != null) return mold.kinds().stream().map(Block::defaultBlockState).toList();
        if (!palette.isEmpty()) return palette;
        boolean road = type == Type.TRAIL || type == Type.SLOPE;
        if (road && v.get(a).is(Terrain.NATURAL)) return List.of(Blocks.COBBLESTONE.defaultBlockState()); // nobody would cross on loose earth
        var s = road ? Cost.plain(v.get(a)) : Terrain.under(Cost.plain(Terrain.clean(v.get(a.relative(face.getOpposite())))));
        return List.of(Terrain.isGround(s) && !s.hasBlockEntity() && !Cost.of(s).impossible() && !Cost.of(s).free() ? s : Blocks.COBBLESTONE.defaultBlockState());
    }

    /** A shape takes the place of air, leaves and small plants, and of nothing else: what is built or is ground stays, and so does a trunk, which may be the beam of a house. */
    private void build(View v, BlockMap out) {
        var kind = Shape.Kind.of(mode);
        var of = stuff(v);
        boolean stands = kind.stands() && face == Direction.UP;
        var foot = new java.util.HashMap<Long, Integer>();
        var parts = new java.util.HashMap<Long, Double>();
        Shape.Part cell = (dx, dy, dz, part) -> {
            int x = a.getX() + dx, y = a.getY() + dy, z = a.getZ() + dz;
            if (!v.loaded(x, z)) return;
            put(v, out, of, part, x, y, z);
            if (!stands) return;
            foot.merge(BlockPos.asLong(x, 0, z), y, Math::min);
            parts.put(BlockPos.asLong(x, 0, z), part);
        };
        if (isSheet()) Loft.each(chain().subList(0, line.split()), chain().subList(line.split(), path.size()), alt ? -amount : amount, radius, line, cell);
        else if (isLine() && (path.size() > 2 || line.dashed() || line.mix() > 0)) Shape.chain(kind == Shape.Kind.SHEET ? Shape.Kind.LINE : kind, chain(), kind == Shape.Kind.SHEET ? 0 : amount, radius, alt, line, cell);
        else Shape.each(kind, b.getX() - a.getX(), b.getY() - a.getY(), b.getZ() - a.getZ(), amount, radius, alt, (x, y, z) -> cell.at(x, y, z, 0));
        foot.forEach((k, y) -> {
            int x = BlockPos.getX(k), z = BlockPos.getZ(k), low = y - 1;
            while (low > y - FOOT && low >= v.minY() && !Terrain.isGround(v.get(x, low, z))) low--;
            if (Terrain.isGround(v.get(x, low, z))) for (int i = low + 1; i < y; i++) put(v, out, of, parts.get(k), x, i, z);
        });
    }

    private void put(View v, BlockMap out, List<BlockState> of, double part, int x, int y, int z) {
        if (y < v.minY() || y > v.maxY()) return;
        var there = v.get(x, y, z);
        if (!Terrain.isOpen(there) && !Terrain.isGrowth(there) || there.is(net.minecraft.tags.BlockTags.LOGS)) return;
        out.put(x, y, z, pick(of, part, x, y, z), false);
        // The other half of a tall plant goes with it, unless a block comes there too.
        for (int i = y + 1; i < y + 4 && v.get(x, i, z).getBlock() instanceof net.minecraft.world.level.block.BushBlock; i++) if (!out.cells.containsKey(BlockPos.asLong(x, i, z))) out.put(x, i, z, BlockMap.AIR, false);
    }

    // ---- pebble

    /** The blocks around a ball, as nothing but solid or not, before and after. */
    private final class Lump {
        final View v;
        final int x0, y0, z0, side = 2 * (radius + 2) + 1;
        final boolean[] was = new boolean[side * side * side], now;
        /** What each cell that is filled will be made of. */
        final BlockState[] made = new BlockState[was.length];

        Lump(View v, BlockPos c) {
            this.v = v;
            x0 = c.getX() - radius - 2;
            y0 = c.getY() - radius - 2;
            z0 = c.getZ() - radius - 2;
            for (int i = 0; i < was.length; i++) was[i] = Terrain.isGround(state(i));
            now = was.clone();
        }

        int x(int i) { return x0 + i % side; }

        int z(int i) { return z0 + i / side % side; }

        int y(int i) { return y0 + i / (side * side); }

        int next(int i, Direction d) { return i + d.getStepX() + d.getStepZ() * side + d.getStepY() * side * side; }

        BlockState state(int i) { return v.get(x(i), y(i), z(i)); }

        /** Whether it has a neighbour across a face that is solid, or that is not. */
        boolean beside(boolean[] in, int i, boolean solid) {
            for (var d : Direction.values()) if (in[next(i, d)] == solid) return true;
            return false;
        }

        boolean inside(int i) {
            int x = i % side, z = i / side % side, y = i / (side * side);
            return x > 0 && y > 0 && z > 0 && x < side - 1 && y < side - 1 && z < side - 1;
        }
    }

    /** The brush is a ball: it goes over walls, ceilings and what is only drawn as well as over the ground. In a selection, it stays inside. */
    private void sculpt(View v, BlockMap out) {
        var c = amount == GROW ? a.relative(face) : a;
        var l = new Lump(v, c);
        boolean only = selection != null && selection.isInside(a);
        var soft = amount == CARVE || amount == GROW ? null : HeightMath.soften(l.was, l.side);
        for (int i = 0; i < l.was.length; i++) {
            int x = l.x(i), y = l.y(i), z = l.z(i);
            if (!inBall(c, x, y, z) || y < v.minY() || y > v.maxY() || !v.loaded(x, z) || only && !selection.isInside(new BlockPos(x, y, z))) continue;
            if (amount == CHIP) soft[i] += 1.5 * (HeightMath.noise(x / 2.3, y / 1.9, z / 2.3, 40503) - 0.5); // bites and bumps that belong to the place
            boolean solid = amount == CARVE ? l.was[i] && !l.beside(l.was, i, false) : amount == GROW ? l.was[i] || l.beside(l.was, i, true) : soft[i] == 0.5 ? l.was[i] : soft[i] > 0.5;
            if (solid == l.was[i]) continue;
            if (solid) {
                var there = l.state(i);
                if (!Terrain.isOpen(there) && !(Terrain.isGrowth(there) && !there.blocksMotion()) || (l.made[i] = like(l, i)) == null) continue;
            }
            l.now[i] = solid;
        }
        // What grows there goes first, and then the shape.
        for (int i = 0; i < l.was.length; i++) {
            if (l.now[i] == l.was[i]) continue;
            if (l.now[i] && Terrain.isGrowth(l.state(i))) Terrain.clearGrowth(v, out, l.x(i), l.y(i) - 1, l.z(i));
            else if (!l.now[i] && Terrain.isGrowth(v.get(l.x(i), l.y(i) + 1, l.z(i)))) Terrain.clearGrowth(v, out, l.x(i), l.y(i), l.z(i));
        }
        for (int i = l.was.length - 1; i >= 0; i--) { // from the top down, so that the skin of the ground goes down with it
            if (!l.now[i] && l.was[i]) {
                out.put(l.x(i), l.y(i), l.z(i), BlockMap.AIR, false);
                var skin = skin(l, i);
                int under = l.next(i, Direction.DOWN);
                if (skin != null && l.now[under] && l.was[under] && l.state(under).is(Terrain.NATURAL)) out.put(l.x(under), l.y(under), l.z(under), skin, false);
            } else if (l.now[i] && l.inside(i)) skinned(l, i, out);
        }
    }

    /** The topsoil that lies over a cell that goes away, or is that cell, when nothing but cells that go away is in between. */
    @Nullable
    private static BlockState skin(Lump l, int i) {
        for (int k = i; k < l.was.length && l.was[k] && !l.now[k]; k += l.side * l.side) {
            var s = l.state(k);
            if (s.is(Terrain.TOPSOIL)) return Terrain.clean(s);
        }
        return null;
    }

    /** Puts a cell that is filled now, and sets right one that was drawn before: grass is only on top, and only what is buried can be just any block. */
    private static void skinned(Lump l, int i, BlockMap out) {
        long k = BlockPos.asLong(l.x(i), l.y(i), l.z(i));
        boolean fresh = !l.was[i], buried = !l.beside(l.now, i, false);
        var drawn = l.v.over();
        if (!fresh && (drawn == null || !drawn.cells.containsKey(k)) || out.cells.containsKey(k) && !fresh) return;
        var s = fresh ? l.made[i] : drawn.get(k);
        boolean covered = s.is(Terrain.TOPSOIL) && l.now[l.next(i, Direction.UP)];
        if (covered) s = Terrain.under(s);
        if (fresh || covered) out.put(k, s, buried && s.is(Terrain.NATURAL));
        else if (!buried && drawn.loose.contains(k)) out.put(k, s, false);
    }

    /** What to fill a cell with: the block there is most of around it, with grass over it when there is grass around. */
    @Nullable
    private static BlockState like(Lump l, int i) {
        var many = new it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap<BlockState>();
        BlockState skin = null;
        for (int dy = -1; dy <= 1; dy++)
            for (int dz = -1; dz <= 1; dz++)
                for (int dx = -1; dx <= 1; dx++) {
                    int n = i + dx + dz * l.side + dy * l.side * l.side;
                    if (!l.was[n]) continue;
                    var s = Cost.plain(Terrain.clean(l.state(n)));
                    if (s.hasBlockEntity() || Cost.of(s).impossible() || Cost.of(s).free() || s.is(net.minecraftforge.common.Tags.Blocks.ORES)
                            || !s.isCollisionShapeFullBlock(l.v.level, l.v.there(new BlockPos(l.x(n), l.y(n), l.z(n))))) continue;
                    if (s.is(Terrain.TOPSOIL)) skin = s;
                    many.addTo(Terrain.under(s), dx == 0 && dy == 0 || dx == 0 && dz == 0 || dy == 0 && dz == 0 ? 3 : 1); // what touches it counts for more
                }
        BlockState best = null;
        for (var e : many.object2IntEntrySet()) if (best == null || e.getIntValue() > many.getInt(best)) best = e.getKey();
        return skin != null && best == Terrain.under(skin) ? skin : best;
    }

    // ---- river

    /** Blocks beyond the edge of a trail where the ground still comes to meet it, one step for each block; what is higher than that is left as a cliff. */
    private static final int BANK = 6;
    /** How fast a trail climbs at most, in blocks a block. */
    private static final double CLIMB = 0.5;

    /** How far the middle of a bridge can be from straight before its ends are too steep for steps of one block. */
    public static int bend(double length, double rise) {
        return Mth.clamp((int) ((length - Math.abs(rise)) / 4), 0, MAX_AMOUNT);
    }

    /** What it is, whether it goes in half steps or not. */
    public static int span(int mode) {
        return mode == STEPPED_BRIDGE ? BRIDGE : mode == STEPPED_GROUND ? GROUND : mode;
    }

    /** Water that deep is no ford any more: a way over the ground goes over it as a bridge, and fills up only what is shallower. */
    private static final int DEEP = 2;

    /** Whether a step of the middle of a way over the ground is over deep water. */
    private static boolean over(double[] step) {
        return step.length > 3 && step[3] > 0;
    }

    /** Whether that ground is at the bottom of deep water: no bank is heaped up there beside a way. */
    private static boolean drowned(View v, int x, int ground, int z) {
        return ground + DEEP <= v.maxY() && v.get(x, ground + DEEP, z).getFluidState().is(net.minecraft.tags.FluidTags.WATER);
    }

    /** Where the water is deep, but for a hole of one block, and with whatever is too short between two deep places to be a bank. */
    private static void banks(boolean[] deep) {
        for (int pass = 0; pass < 2; pass++) {
            boolean of = pass == 0; // first the small islands go, and then the small holes
            for (int i = 0, from = 0; i <= deep.length; i++) {
                if (i < deep.length && deep[i] != of) continue;
                if (i > from && i - from < (of ? 5 : 3) && (!of || from > 0 && i < deep.length)) java.util.Arrays.fill(deep, from, i, of);
                from = i + 1;
            }
        }
    }

    /** The middle of the trail, {@code {x, height of the ground, z}} at each step; over the ground there is one more, 1 where it is over deep water. */
    public List<double[]> middle(View v) {
        return walk(v).line();
    }

    private Curve.Run walk(View v) {
        var points = points();
        boolean loop = loops();
        var flat = points.stream().map(p -> new double[]{p.getX(), p.getZ()}).toList();
        var way = line.straight() ? Curve.run(flat, true, loop) : Curve.walked(flat, loop);
        var over = way.line();
        double[] gone = Curve.gone(over), high = new double[gone.length];
        double all = gone[gone.length - 1];
        // What somebody raised is as high as they said, and so are the ends of whatever goes over nothing.
        var at = new ArrayList<Double>();
        var tall = new ArrayList<Double>();
        boolean ground = span(mode) == GROUND, set = shaped();
        var deep = new boolean[high.length];
        if (!ground) for (int i = 0; i < points.size(); i++) {
            if (i == 0 || i == points.size() - 1 || line.holds(i)) mark(at, tall, gone[way.at()[i]], points.get(i).getY());
        }
        if (!ground && set) high = Curve.pass(array(at), array(tall), gone, loop ? all : 0, line.straight());
        else if (!ground) { // only its ends rest on something: from one to the other it goes straight, or in an arch
            double arch = arched(all) * (alt ? -1 : 1);
            if (arch != 0) for (int pass = 0; pass < 3; pass++) { // its crest is as high as a whole block, or it would have a lonely one on top
                double crest = arch(0, arch);
                for (double u = 0; u <= 1; u += 0.01) crest = alt ? Math.min(crest, arch(u, arch)) : Math.max(crest, arch(u, arch));
                arch += Math.round(crest) - crest;
            }
            for (int i = 0; i < high.length; i++) high[i] = arch == 0 && span(mode) == BRIDGE ? Curve.floor(a.getY(), b.getY(), gone[i], all) : arch(all == 0 ? 0 : gone[i] / all, arch);
        } else {
            var land = new double[over.size()];
            int ref = a.getY();
            for (int i = 0; i < land.length; i++) {
                int x = (int) Math.round(over.get(i)[0]), z = (int) Math.round(over.get(i)[1]), y = Terrain.surface(v, x, z, ref);
                if (y == Terrain.NONE) y = ref;
                int bed = y;
                while (y < v.maxY() && v.get(x, y + 1, z).getFluidState().is(net.minecraft.tags.FluidTags.WATER)) y++; // over water it goes at its height
                deep[i] = y - bed >= DEEP;
                land[i] = ref = y;
            }
            banks(deep);
            for (int i = 0; i < land.length; i++) if (deep[i]) land[i]++; // a floor is over the water, and not in it
            high = Curve.around(over, land, loop, (l, h) -> Curve.grade(l, h, CLIMB));
            if (line.held() != 0) { // the land comes up to what was raised, and goes down with what was sunk
                for (int i = 0; i < points.size(); i++) mark(at, tall, gone[way.at()[i]], line.holds(i) ? points.get(i).getY() - high[way.at()[i]] : 0);
                var more = Curve.pass(array(at), array(tall), gone, loop ? all : 0, line.straight());
                for (int i = 0; i < high.length; i++) high[i] += more[i];
                high = Curve.around(over, high, loop, (l, h) -> Curve.eased(l, h, 1));
            }
            // Level from bank to bank: what it has to climb it climbs before the water.
            var least = new double[land.length];
            for (int i = 0; i < least.length; i++) least[i] = deep[i] ? land[i] : Double.NEGATIVE_INFINITY;
            for (int lap = 0; lap < (loop ? 2 : 1); lap++) {
                if (loop) least[0] = least[least.length - 1] = Math.max(least[0], least[least.length - 1]);
                for (int i = 1; i < least.length; i++) least[i] = Math.max(least[i], least[i - 1] - CLIMB * Curve.far(over.get(i - 1), over.get(i)));
                for (int i = least.length - 2; i >= 0; i--) least[i] = Math.max(least[i], least[i + 1] - CLIMB * Curve.far(over.get(i), over.get(i + 1)));
            }
            for (int i = 0; i < high.length; i++) high[i] = Math.max(high[i], least[i]);
        }
        var out = new ArrayList<double[]>();
        for (int i = 0; i < high.length; i++) out.add(ground ? new double[]{over.get(i)[0], high[i], over.get(i)[1], deep[i] ? 1 : 0} : new double[]{over.get(i)[0], high[i], over.get(i)[1]});
        return new Curve.Run(out, way.at());
    }

    /** Whether a way that goes over nothing has more to say of its heights than its two ends. */
    private boolean shaped() {
        boolean some = loops();
        for (int i = 1; i < path.size() - 1; i++) some |= line.holds(i);
        return some;
    }

    /** How far the middle of a bridge that long is from straight, up or down. */
    private int arched(double length) {
        return span(mode) != BRIDGE || shaped() ? 0 : Math.min(amount, bend(length, b.getY() - a.getY()));
    }

    /** One more place where the height is known; none two times. */
    private static void mark(List<Double> at, List<Double> tall, double gone, double high) {
        if (!at.isEmpty() && gone - at.get(at.size() - 1) < 1e-6) {
            if (high != 0) tall.set(tall.size() - 1, high);
            return;
        }
        at.add(gone);
        tall.add(high);
    }

    private static double[] array(List<Double> l) {
        return l.stream().mapToDouble(Double::doubleValue).toArray();
    }

    /** The height of an arch from one end to the other, so far along it from 0 to 1, that is so much higher in its middle than a straight one. */
    private double arch(double u, double by) {
        return Mth.lerp(u, a.getY(), b.getY()) + 4 * by * u * (1 - u);
    }

    /** A way over the ground: level from side to side, never too steep to walk, with banks that come to meet it. */
    private void trail(View v, BlockMap out) {
        var mid = middle(v);
        if (mid.size() < 2) return;
        int pad = radius + (mold == null ? 0 : mold.half() + 1) + BANK + 1, x0 = Integer.MAX_VALUE, z0 = x0, x1 = Integer.MIN_VALUE, z1 = x1;
        for (var m : mid) {
            x0 = Math.min(x0, (int) Math.floor(m[0]) - pad);
            z0 = Math.min(z0, (int) Math.floor(m[2]) - pad);
            x1 = Math.max(x1, (int) Math.ceil(m[0]) + pad);
            z1 = Math.max(z1, (int) Math.ceil(m[2]) + pad);
        }
        if ((long) (x1 - x0) * (z1 - z0) > 512 * 512) return; // no cover allows it, and it would be long work for nothing
        var p = new Patch(v, x0, z0, x1, z1, 1, a.getY());
        if (mold != null) {
            cast(v, out, p, mid, new Cast(mold, radius, mid, pad, p.x0, p.z0, p.w, p.d, loops()));
            return;
        }
        var l = new Lane(mid, pad, p.x0, p.z0, p.w, p.d, loops());
        if (span(mode) == BRIDGE) {
            bridge(v, out, p, mid, l, null);
            return;
        }
        if (mode == TUNNEL) {
            var top = new int[l.far.length];
            for (int i = 0; i < top.length; i++) top[i] = vault(l.far[i], radius);
            var of = palette.isEmpty() ? null : paving(stuff(v), false);
            tunnel(v, out, p, l.high, top, of == null ? stuff(v) : of.under(), !palette.isEmpty(), l.parts());
            if (of != null) floor(v, out, p, l, of);
            return;
        }
        var steps = mode == STEPPED_GROUND || !palette.isEmpty() ? paving(stuff(v), mode == STEPPED_GROUND) : null;
        boolean earth = steps == null && palette.isEmpty();
        var off = new double[l.far.length];
        for (int i = 0; i < off.length; i++) off[i] = l.far[i] - (earth ? worn(p.x(i), p.z(i)) : edge());
        var on = tidy(off, p.w);
        if (line.dashed()) for (int i = 0; i < on.length; i++) on[i] &= line.on(l.gone[i], l.all, loops());
        var deep = new boolean[off.length];
        boolean wet = false;
        for (int i = 0; i < off.length; i++) {
            wet |= deep[i] = l.far[i] < Double.MAX_VALUE && over(mid.get(l.step[i]));
            if (deep[i] || p.old[i] == Terrain.NONE || l.far[i] == Double.MAX_VALUE) {
                on[i] = false;
                continue;
            }
            double h = steps != null && steps.halves() ? Math.floor(l.high[i] + 0.25) : Math.round(l.high[i]);
            if (off[i] > BANK || !on[i] && drowned(v, p.x(i), p.old[i], p.z(i))) continue;
            int beside = on[i] ? 0 : Math.max(1, Mth.ceil(off[i]));
            p.now[i] = Mth.clamp(p.old[i], h - beside, h + beside);
            p.in[i] = true;
        }
        if (steps != null) tread(v, out, p, l.high, on, steps, l.parts(), l.way);
        else {
            settle(v, out, p, false);
            for (int i = 0; i < off.length; i++) {
                if (!on[i]) continue;
                int x = p.x(i), z = p.z(i), y = (int) p.now[i];
                if (y == p.old[i]) Terrain.clearGrowth(v, out, x, y, z);
                out.put(x, y, z, earth ? Blocks.DIRT_PATH.defaultBlockState() : pick(palette, l.part(i), x, y, z), false);
            }
        }
        if (wet) bridge(v, out, p, mid, l, deep);
    }

    /** The floor of a tunnel, with a slab or stairs in it where it goes up or down. */
    private void floor(View v, BlockMap out, Patch p, Lane l, Paving of) {
        var on = new boolean[l.far.length];
        for (int i = 0; i < on.length; i++) on[i] = vault(l.far[i], radius) > 0 && !l.past[i] && v.loaded(p.x(i), p.z(i));
        var f = new Steps.Floor(l.high, on, p.w, of.halves(), of.steep(), l.way);
        for (int i = 0; i < on.length; i++) {
            if (!on[i] || f.ground(i) < v.minY() || f.at[i] > v.maxY()) continue;
            int x = p.x(i), y = f.at[i], z = p.z(i);
            if (f.ground(i) < y) lay(v, out, of.under(), l.part(i), x, y - 1, z);
            piece(out, of, l.part(i), f, i, x, y, z);
        }
        turn(v, out, p, f);
    }

    /** What a line goes over: how far each column is from its middle, how high the line is there, and how far along it that is. */
    private static final class Lane {
        final double[] far, high, gone;
        /** The step of the line that is closest. */
        final int[] step;
        /** From one end to the other; and whether a column is beyond one of them. */
        final double all;
        final boolean[] past;
        /** Where it goes there. */
        final Direction[] way;

        Lane(List<double[]> mid, int pad, int x0, int z0, int w, int d, boolean loop) {
            far = new double[w * d];
            high = new double[far.length];
            gone = new double[far.length];
            step = new int[far.length];
            past = new boolean[far.length];
            way = new Direction[far.length];
            var sides = Cast.sides(mid);
            java.util.Arrays.fill(far, Double.MAX_VALUE);
            double run = 0;
            int last = mid.size() - 2;
            for (int k = 0; k <= last; k++) {
                double[] a = mid.get(k), b = mid.get(k + 1);
                double dx = b[0] - a[0], dz = b[2] - a[2], l = Math.hypot(dx, dz); // none at all when somebody still aims at the post they set
                for (int x = Math.max(x0, Mth.floor(Math.min(a[0], b[0])) - pad); x <= Math.min(x0 + w - 1, Mth.ceil(Math.max(a[0], b[0])) + pad); x++)
                    for (int z = Math.max(z0, Mth.floor(Math.min(a[2], b[2])) - pad); z <= Math.min(z0 + d - 1, Mth.ceil(Math.max(a[2], b[2])) + pad); z++) {
                        double t = l < 1e-9 ? 0 : ((x - a[0]) * dx + (z - a[2]) * dz) / (l * l), in = Mth.clamp(t, 0, 1), is = Math.hypot(x - a[0] - in * dx, z - a[2] - in * dz);
                        int i = (z - z0) * w + x - x0;
                        if (is >= far[i] - 1e-6) continue;
                        far[i] = is;
                        high[i] = Mth.lerp(in, a[1], b[1]);
                        gone[i] = run + in * l;
                        step[i] = in > 0.5 ? k + 1 : k;
                        way[i] = sides[k];
                        past[i] = !loop && (k == 0 && t * l < -0.5 - 1e-6 || k == last && (t - 1) * l > 0.5 + 1e-6);
                    }
                run += l;
            }
            all = run;
        }

        /** How far along it a column is, from 0 to 1. */
        double part(int i) {
            return all < 1e-9 ? 0 : gone[i] / all;
        }

        double[] parts() {
            var out = new double[gone.length];
            for (int i = 0; i < out.length; i++) out[i] = part(i);
            return out;
        }
    }

    /** How far from its middle a way goes that is laid with care. A little more than half a block: where it goes aslant its two edges then step aside one after the other, and not both at once. */
    private double edge() {
        return radius + 0.7;
    }

    /** The same of a way that was only trodden: now wider and now narrower, a few steps at a time. */
    private double worn(int x, int z) {
        return radius == 0 ? 0.7 : radius + Mth.clamp(0.6 + 1.9 * (HeightMath.noise(x * 0.19, z * 0.19, 311) - 0.5) + 0.5 * (HeightMath.noise(x * 0.47, z * 0.47, 733) - 0.5), -0.25, 1.6);
    }

    /** What is inside of an edge, without the single blocks that stick out of it and the single ones that are missing. */
    private boolean[] tidy(double[] off, int w) {
        var on = new boolean[off.length];
        for (int i = 0; i < on.length; i++) on[i] = off[i] <= 0;
        for (int pass = 0; pass < 2; pass++) {
            var was = on.clone();
            for (int i = w; i < on.length - w; i++) {
                if (off[i] > 2) continue;
                int n = (was[i - 1] ? 1 : 0) + (was[i + 1] ? 1 : 0) + (was[i - w] ? 1 : 0) + (was[i + w] ? 1 : 0);
                on[i] = was[i] ? n > 1 || radius == 0 : n > 2;
            }
        }
        return on;
    }

    /** Air over a floor for somebody to pass, and blocks between two piers. */
    private static final int ROOM = 3, SPAN = 10;

    /** Puts a block where there is nothing firm yet. */
    private void lay(View v, BlockMap out, List<BlockState> of, double part, int x, int y, int z) {
        if (y >= v.minY() && y <= v.maxY() && v.loaded(x, z) && !Terrain.isGround(v.get(x, y, z))) out.put(x, y, z, pick(of, part, x, y, z), false);
    }

    /** What does not fall, of what a floor over nothing is to be made of. */
    private List<BlockState> firm(List<BlockState> of) {
        var firm = of.stream().filter(s -> !falls(s)).toList();
        if (firm.isEmpty()) return List.of(Blocks.COBBLESTONE.defaultBlockState());
        if (line.mix() == 0 || firm.size() == of.size()) return firm;
        var out = new ArrayList<BlockState>(); // each has its stretch of the way: the one of what falls goes to its neighbour
        for (int i = 0; i < of.size(); i++)
            for (int far = 0; out.size() <= i; far++) for (int n : new int[]{i - far, i + far}) if (out.size() <= i && n >= 0 && n < of.size() && !falls(of.get(n))) out.add(of.get(n));
        return out;
    }

    private static boolean falls(BlockState s) {
        return s.getBlock() instanceof net.minecraft.world.level.block.FallingBlock;
    }

    /**
     * A floor from one end to the other. Straight it stands on piers, bent upwards it carries itself, and bent downwards it hangs.
     *
     * @param only the columns that get it, where the rest of the way is on the ground
     */
    private void bridge(View v, BlockMap out, Patch p, List<double[]> mid, Lane l, @Nullable boolean[] only) {
        var of = firm(stuff(v));
        int arch = only != null ? 0 : arched(l.all);
        var steps = paving(of, mode == STEPPED_BRIDGE || mode == STEPPED_GROUND);
        var off = new double[l.far.length];
        for (int i = 0; i < off.length; i++) off[i] = l.past[i] ? BANK : l.far[i] - edge();
        var on = tidy(off, p.w);
        for (int i = 0; i < on.length; i++) on[i] &= !l.past[i] && line.on(l.gone[i], l.all, loops()) && v.loaded(p.x(i), p.z(i)) && (only == null || only[i]);
        var f = steps == null ? null : new Steps.Floor(l.high, on, p.w, steps.halves(), steps.steep(), l.way);
        if (f != null) of = steps.under();
        var flat = f == null ? of : steps.level();
        var floor = new int[off.length];
        for (int i = 0; i < off.length; i++) if (on[i]) floor[i] = f == null ? (int) Math.round(l.high[i]) : f.at[i];
        for (int i = 0; i < off.length; i++) if (on[i]) for (int y = floor[i] + 1; y <= floor[i] + ROOM; y++) Terrain.clear(v, out, p.x(i), y, p.z(i), false);
        for (int i = 0; i < off.length; i++) {
            if (!on[i]) continue;
            double u = l.all < 1e-9 ? 0 : l.gone[i] / l.all;
            int x = p.x(i), z = p.z(i), h = f == null ? floor[i] : f.ground(i), under = alt ? 0 : (int) Math.round(0.7 * arch * (1 - 4 * u * (1 - u))); // an arch is thicker where it rests
            if (line.held() != 0) for (int n : new int[]{i - 1, i + 1, i - p.w, i + p.w}) if (n >= 0 && n < on.length && on[n]) under = Math.max(under, floor[i] - floor[n] - 1); // where it climbs faster than one can walk there is no hole
            for (int y = h - under; y < h; y++) lay(v, out, of, u, x, y, z);
            boolean half = f != null && h < floor[i];
            if (half && h >= v.minY() && h < v.maxY()) {
                if (!Terrain.isGround(v.get(x, h, z))) out.put(x, h, z, under > 0 || !f.half[i] ? pick(of, u, x, h, z) : Paving.hung(pick(steps.half(), u, x, h, z)), false);
                piece(out, steps, u, f, i, x, h + 1, z);
            } else if (h >= v.minY() && h <= v.maxY()) { // on the land too, or it would begin with a hole here and a plank there
                var there = v.get(x, h, z);
                if (!Terrain.isGround(there) || there.is(Terrain.NATURAL)) out.put(x, h, z, pick(under > 0 ? of : flat, u, x, h, z), false);
            }
            rest(v, out, x, h - under - 1, z, pick(of, u, x, h - under - 1, z));
        }
        if (f != null) turn(v, out, p, f);
        if (arch == 0) piers(v, out, mid, l.all, of, radius);
    }

    /** Where a floor is only one block over dry land it lies on it: nobody builds a gap that a cat would not fit in. */
    private static void rest(View v, BlockMap out, int x, int y, int z, BlockState s) {
        if (y <= v.minY() || Terrain.isGround(v.get(x, y, z)) || !v.get(x, y, z).getFluidState().isEmpty() || !Terrain.isGround(v.get(x, y - 1, z)) || out.get(BlockPos.asLong(x, y, z)) != null) return;
        out.put(x, y, z, s, false);
    }

    /** They stand only where there is nothing under the floor, as far from the banks as from each other. */
    private void piers(View v, BlockMap out, List<double[]> mid, double all, List<BlockState> of, int wide) {
        int n = mid.size();
        var open = new boolean[n + 1];
        for (int k = 0; k < n; k++) {
            int x = (int) Math.round(mid.get(k)[0]), z = (int) Math.round(mid.get(k)[2]), low = (int) Math.round(mid.get(k)[1]) - 1;
            open[k] = (span(mode) == BRIDGE || over(mid.get(k))) && v.loaded(x, z) && !Terrain.isGround(v.get(x, low, z)) && !Terrain.isGround(v.get(x, low - 1, z));
        }
        double step = all / (n - 1);
        for (int k = 0, from = -1; k <= n; k++) {
            if (open[k] && from < 0) from = k;
            if (open[k] || from < 0) continue;
            int spans = Mth.ceil((k - from) * step / SPAN);
            for (int s = 1; s < spans; s++) pier(v, out, mid, Mth.clamp(from + (int) Math.round((double) (k - 1 - from) * s / spans), 1, n - 2), of, wide);
            from = -1;
        }
    }

    /** One on each side, and a beam from one to the other that the floor lies on. */
    private void pier(View v, BlockMap out, List<double[]> mid, int k, List<BlockState> of, int wide) {
        var m = mid.get(k);
        double dx = mid.get(k + 1)[0] - mid.get(k - 1)[0], dz = mid.get(k + 1)[2] - mid.get(k - 1)[2], l = Math.max(1e-6, Math.hypot(dx, dz));
        int top = (int) Math.floor(m[1] + 0.01) - 1;
        double part = k / (mid.size() - 1.0);
        for (double side = -wide; side <= wide; side += 0.5) {
            int x = (int) Math.round(m[0] - dz / l * side), z = (int) Math.round(m[2] + dx / l * side);
            lay(v, out, of, part, x, top, z);
            var over = out.get(BlockPos.asLong(x, top + 1, z)); // a floor of slabs would hang half a block over it
            if (over != null && Paving.piece(over) && over.hasProperty(net.minecraft.world.level.block.SlabBlock.TYPE) && over.getValue(net.minecraft.world.level.block.SlabBlock.TYPE) == net.minecraft.world.level.block.state.properties.SlabType.TOP) out.put(x, top + 1, z, Paving.whole(over), false);
        }
        for (int side = wide == 0 ? 0 : -1; side <= (wide == 0 ? 0 : 1); side += 2) {
            int x = (int) Math.round(m[0] - dz / l * wide * side), z = (int) Math.round(m[2] + dx / l * wide * side), low = top;
            if (!v.loaded(x, z)) continue;
            while (low > top - 2 * FOOT && low >= v.minY() && !Terrain.isGround(v.get(x, low, z))) low--;
            if (Terrain.isGround(v.get(x, low, z))) for (int y = low + 1; y <= top; y++) lay(v, out, of, part, x, y, z);
        }
    }

    /** A way by its mold: over the ground, over nothing, or through the rock. */
    private void cast(View v, BlockMap out, Patch p, List<double[]> mid, Cast c) {
        int span = span(mode), n = c.side.length;
        var on = new boolean[n];
        var spans = new int[n]; // over deep water a way over the ground is a bridge
        boolean wet = false;
        for (int i = 0; i < n; i++) {
            spans[i] = span == GROUND && c.off[i] < Double.MAX_VALUE && over(mid.get(c.step[i])) ? BRIDGE : span;
            on[i] = c.in(i) && v.loaded(p.x(i), p.z(i)) && (spans[i] != GROUND || p.old[i] != Terrain.NONE);
            wet |= on[i] && spans[i] != span;
        }
        var f = mode == STEPPED_GROUND || mode == STEPPED_BRIDGE ? new Steps.Floor(c.high, on, p.w) : null;
        var floor = new int[n];
        for (int i = 0; i < n; i++) if (on[i]) floor[i] = f == null ? (int) Math.round(c.high[i]) : f.at[i];
        if (span == GROUND) {
            for (int i = 0; i < n; i++) {
                if (spans[i] != GROUND || p.old[i] == Terrain.NONE || c.off[i] > BANK || !on[i] && drowned(v, p.x(i), p.old[i], p.z(i))) continue;
                double h = Math.round(c.high[i]);
                p.now[i] = on[i] ? f == null ? h : f.ground(i) : Mth.clamp(p.old[i], h - Math.ceil(c.off[i]), h + Math.ceil(c.off[i]));
                p.in[i] = true;
            }
            settle(v, out, p, false);
        } else if (span == TUNNEL) {
            var top = new int[n];
            for (int i = 0; i < n; i++) {
                if (!on[i]) continue;
                int own = mold.top(c.of(i)); // up to its roof, where it has one
                top[i] = own >= ROOM ? own : vault(Math.min(Math.abs(c.side[i]), mold.half() + radius), mold.half() + radius);
            }
            var wall = mold.at(0, 0, mold.calm(0));
            tunnel(v, out, p, c.high, top, List.of(wall != null && wall.canOcclude() ? wall : Blocks.COBBLESTONE.defaultBlockState()), false, null);
        }
        var laid = new it.unimi.dsi.fastutil.longs.LongArrayList();
        for (int i = 0; i < n; i++) if (on[i]) clear(v, out, p.x(i), floor[i], p.z(i), Math.max(ROOM, mold.top(c.of(i))), spans[i]);
        for (int i = 0; i < n; i++) if (on[i]) lay(v, out, p, c, f, i, floor[i], spans[i], laid);
        if (wet && !mold.stands()) piers(v, out, mid, c.all, List.of(Paving.whole(firm(stuff(v)).get(0))), mold.half() + radius);
        for (int i = p.w; i < n - p.w; i++) if (on[i]) for (int o : new int[]{i - 1, i + 1, i - p.w, i + p.w}) if (on[o] && floor[o] == floor[i] + 1) climb(v, out, p, c, i, o, floor[i], laid);
        Joints.fit(v.level, q -> {
            var s = out.get(q.asLong());
            return s != null ? s : v.get(q);
        }, out, laid);
    }

    /** Where the way goes up by a block a rail would come apart: the lower side of it is as high as the other there. A fence gets one more on top, and a post is a block taller, with its lamp above. */
    private void climb(View v, BlockMap out, Patch p, Cast c, int low, int high, int floor, it.unimi.dsi.fastutil.longs.LongArrayList laid) {
        if (!c.rail(low) || !c.rail(high) || c.of(low) != c.of(high)) return;
        int side = c.of(low), along = c.along[low], top = 0;
        for (int up = 1; up <= Mold.UP; up++) if (mold.at(side, up, along) != null && Joints.holds(mold.at(side, up, along))) top = up; // the topmost piece of it is what the hand goes along
        boolean post = top == 0;
        for (int up = post ? Mold.UP : top; up >= (post ? 1 : top); up--) {
            int y = floor + up + 1;
            var s = mold.at(side, up, along);
            long k = BlockPos.asLong(p.x(low), y, p.z(low));
            if (s == null || y > v.maxY() || !post && out.get(k) != null && !out.get(k).isAir()) continue;
            if (out.get(k) == null && !Terrain.isOpen(v.get(BlockPos.of(k)))) return;
            out.put(k, s, false);
            laid.add(k);
        }
    }

    /** Room over a floor for whoever goes there, and for what stands on it. */
    private static void clear(View v, BlockMap out, int x, int floor, int z, int room, int span) {
        if (span == GROUND) Terrain.clearGrowth(v, out, x, floor, z);
        for (int y = floor + 1; y <= Math.min(floor + room, v.maxY()); y++) if (out.get(BlockPos.asLong(x, y, z)) == null) Terrain.clear(v, out, x, y, z, span == TUNNEL);
    }

    /** One column of a way: its slice of the mold, and what holds it up. */
    private void lay(View v, BlockMap out, Patch p, Cast c, @Nullable Steps.Floor f, int i, int floor, int span, it.unimi.dsi.fastutil.longs.LongArrayList laid) {
        int side = c.of(i), along = c.along[i], x = p.x(i), z = p.z(i);
        var turn = Mold.towards(c.way[i]);
        for (int up = -Mold.DOWN; up <= Mold.UP; up++) {
            var s = mold.at(side, up, along);
            int y = floor + up;
            if (s == null || y < v.minY() || y > v.maxY()) continue;
            if (up < 0 && span == BRIDGE && Terrain.isGround(v.get(x, y, z))) continue; // where it comes to the land it goes into it
            s = s.rotate(v.level, new BlockPos(x, y, z), turn);
            var of = up == 0 && f != null ? Steps.of(s) : null;
            if (of != null && Paving.piece(s) && mold.at(side, 1, along) == null) { // a kerb of slabs, or stairs at the edge: as they were put there, but for the half step that the floor beside them makes
                s = Paving.painted(s, f.half[i], f.rise[i]);
                var under = f.half[i] && s != null ? Paving.hung(of.slab()) : of.whole();
                for (int r = f.ground(i); r < y; r++) if ((span == BRIDGE || s == null) && !Terrain.isGround(v.get(x, r, z)) && mold.at(side, r - floor, along) == null) out.put(x, r, z, under, false);
                if (s == null) continue;
            } else if (of != null) { // in half steps, but for what has something on it: that would stand on air
                boolean bare = mold.at(side, 1, along) == null;
                s = bare && f.half[i] ? of.slab() : bare && f.rise[i] != null ? of.rising(f.rise[i]) : of.whole();
                for (int r = f.ground(i); span == BRIDGE && r < y; r++) if (!Terrain.isGround(v.get(x, r, z)) && mold.at(side, r - floor, along) == null) out.put(x, r, z, f.half[i] ? Paving.hung(of.slab()) : of.whole(), false);
            }
            out.put(x, y, z, s, false);
            laid.add(BlockPos.asLong(x, y, z));
            if (span == BRIDGE && s.getBlock() instanceof net.minecraft.world.level.block.FallingBlock && mold.at(side, up - 1, along) == null) lay(v, out, List.of(Blocks.COBBLESTONE.defaultBlockState()), 0, x, y - 1, z); // gravel over nothing would not stay
        }
        int low = mold.bottom(side, along);
        if (span != BRIDGE || low > 0) return;
        if (!mold.foot(side, along)) {
            var under = mold.at(side, low, along).rotate(v.level, new BlockPos(x, floor + low, z), turn);
            rest(v, out, x, floor + low - 1, z, under.isCollisionShapeFullBlock(v.level, new BlockPos(x, floor + low, z)) ? under : Blocks.DIRT.defaultBlockState());
            return;
        }
        var s = mold.at(side, low, along).rotate(v.level, new BlockPos(x, floor + low, z), turn);
        int top = floor + low - 1, y = top;
        while (y > top - 2 * FOOT && y >= v.minY() && !Terrain.isGround(v.get(x, y, z))) y--;
        if (!Terrain.isGround(v.get(x, y, z))) return;
        for (int r = y + 1; r <= top; r++) {
            out.put(x, r, z, s, false);
            laid.add(BlockPos.asLong(x, r, z));
        }
    }

    /** How high a vault is over its floor, so far from the middle; 0 outside of it. */
    private static int vault(double far, int radius) {
        double d = far / (radius + 0.5);
        return d > 1 ? 0 : radius == 0 ? ROOM : Math.max(ROOM, 2 + (int) Math.round(0.2 + (radius + 0.6) * Math.sqrt(1 - d * d)));
    }

    /**
     * Hollow from one end to the other. What would come in, water or loose gravel, is walled off.
     *
     * @param top   how high it is over each column
     * @param lined with the blocks that were picked the whole of it is lined
     */
    private void tunnel(View v, BlockMap out, Patch p, double[] high, int[] top, List<BlockState> of, boolean lined, @Nullable double[] part) {
        var hollow = new LongOpenHashSet();
        for (int i = 0; i < top.length; i++) {
            if (top[i] <= 0 || !v.loaded(p.x(i), p.z(i))) continue;
            int h = (int) Math.round(high[i]);
            for (int y = Math.max(h + 1, v.minY()); y <= Math.min(h + top[i], v.maxY()); y++) hollow.add(BlockPos.asLong(p.x(i), y, p.z(i)));
        }
        hollow.forEach((long c) -> Terrain.clear(v, out, BlockPos.getX(c), BlockPos.getY(c), BlockPos.getZ(c), true));
        hollow.forEach((long c) -> {
            for (var d : Direction.values()) {
                long k = BlockPos.offset(c, d);
                if (hollow.contains(k)) continue;
                int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
                double at = part == null ? 0 : part[(BlockPos.getZ(c) - p.z0) * p.w + BlockPos.getX(c) - p.x0];
                var s = v.get(x, y, z);
                boolean firm = Terrain.isGround(s), floor = d == Direction.DOWN;
                if (!firm && floor || !s.getFluidState().isEmpty() && !firm || !floor && s.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) {
                    out.put(k, pick(of, at, x, y, z), false);
                } else if (lined && (firm ? s.is(Terrain.NATURAL) : roofed(p, x, y, z))) out.put(k, pick(of, at, x, y, z), false);
            }
        });
    }

    /** Whether there is ground over that place. */
    private static boolean roofed(Patch p, int x, int y, int z) {
        int i = (z - p.z0) * p.w + x - p.x0;
        return x >= p.x0 && x < p.x0 + p.w && z >= p.z0 && z < p.z0 + p.d && p.old[i] != Terrain.NONE && p.old[i] > y;
    }

    /** Where the middle of the river goes, {@code {x, z}} at each step: through every bend it was given, or, with none, wandering as it likes. */
    public List<double[]> course() {
        return bed().line();
    }

    private Curve.Run bed() {
        double length = Math.sqrt(a.distSqr(b)), width = Math.max(1, radius);
        if (!path.isEmpty() || line.straight()) {
            var points = points().stream().map(q -> new double[]{q.getX(), q.getZ()}).toList();
            return Curve.run(points, line.straight(), loops());
        }
        long seed = a.asLong() ^ b.asLong();
        double ux = length == 0 ? 1 : (b.getX() - a.getX()) / length, uz = length == 0 ? 0 : (b.getZ() - a.getZ()) / length;
        int steps = Math.max(1, (int) Math.ceil(length));
        var out = new ArrayList<double[]>();
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps, off = HeightMath.meander(t, length, width, seed);
            out.add(new double[]{Mth.lerp(t, a.getX(), b.getX()) - uz * off, Mth.lerp(t, a.getZ(), b.getZ()) + ux * off});
        }
        return new Curve.Run(out, new int[]{0, steps});
    }

    private void river(View v, BlockMap out) {
        double width = Math.max(1, radius);
        int depth = Math.max(1, amount), pad = (int) Math.ceil(width * 3.2) + 2;
        int from = Terrain.surface(v, a.getX(), a.getZ(), a.getY()), to = Terrain.surface(v, b.getX(), b.getZ(), b.getY());
        if (from == Terrain.NONE || to == Terrain.NONE) return;
        int water = Math.min(from, to);
        for (var q : path) {
            int y = Terrain.surface(v, q.getX(), q.getZ(), q.getY());
            if (y != Terrain.NONE) water = Math.min(water, y);
        }
        water--;
        // A path of points close together; each column takes the nearest one.
        var course = course();
        int steps = course.size() - 1;
        double[] px = new double[steps + 1], pz = new double[steps + 1];
        double x0 = a.getX(), z0 = a.getZ(), x1 = x0, z1 = z0;
        for (int i = 0; i <= steps; i++) {
            px[i] = course.get(i)[0];
            pz[i] = course.get(i)[1];
            x0 = Math.min(x0, px[i]);
            z0 = Math.min(z0, pz[i]);
            x1 = Math.max(x1, px[i]);
            z1 = Math.max(z1, pz[i]);
        }
        if ((x1 - x0 + 2 * pad) * (z1 - z0 + 2 * pad) > 512 * 512) return; // no cover allows it
        var p = new Patch(v, (int) Math.floor(x0) - pad, (int) Math.floor(z0) - pad, (int) Math.ceil(x1) + pad, (int) Math.ceil(z1) + pad, 1, a.getY());
        for (int i = 0; i < p.now.length; i++) {
            if (p.old[i] == Terrain.NONE) continue;
            int x = p.x(i), z = p.z(i);
            double best = Double.MAX_VALUE;
            for (int k = 0; k <= steps; k++) best = Math.min(best, (x - px[k]) * (x - px[k]) + (z - pz[k]) * (z - pz[k]));
            double s = Math.sqrt(best) / (width + 0.4);
            if (s <= 1) {
                p.now[i] = Math.min(p.old[i], water - depth * (1 - s * s) + 0.35);
                p.in[i] = true;
            } else if (s < 2.6 && p.old[i] > water) {
                double k = (s - 1) / 1.6;
                p.now[i] = Mth.lerp(k * k * (3 - 2 * k), water + 0.6, p.old[i]);
                p.in[i] = p.now[i] < p.old[i];
            }
        }
        settle(v, out, p, false);
        if (alt) return;
        for (int i = 0; i < p.now.length; i++) {
            if (!p.in[i]) continue;
            for (int y = (int) Math.round(p.now[i]) + 1; y <= water; y++) out.put(p.x(i), y, p.z(i), Blocks.WATER.defaultBlockState(), false);
        }
    }
}
