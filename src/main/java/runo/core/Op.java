package runo.core;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
 * @param b      block it ends on (slope and river)
 * @param face   side of the block that was grabbed
 * @param amount blocks to pull or push, passes of smoothing, height of a mountain, depth of a river
 * @param radius brush radius, when there is no selection around {@code a}
 * @param alt    the rune's second mode
 * @param erase  takes back what is drawn under the brush, instead of drawing
 */
public record Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, boolean alt,
                 @Nullable BoundingBox selection, List<BlockState> palette, boolean erase) {
    public enum Type { PLAIN, WIND, SLOPE, SPROUT, WELL, MOSS, RIVER, MOUNTAIN }

    public static final int MAX_RADIUS = 48, MAX_AMOUNT = 96, MAX_PALETTE = 6;

    public Op {
        amount = Mth.clamp(amount, 0, MAX_AMOUNT);
        radius = Mth.clamp(radius, 0, MAX_RADIUS);
        palette = List.copyOf(palette.subList(0, Math.min(palette.size(), MAX_PALETTE)));
    }

    public Op(Type type, BlockPos a, BlockPos b, Direction face, int amount, int radius, boolean alt, @Nullable BoundingBox selection, List<BlockState> palette) {
        this(type, a, b, face, amount, radius, alt, selection, palette, false);
    }

    /** The other side of a rune: its brush, and only the brush, gives back what was there before the drawing. */
    public static Op eraser(Type type, BlockPos at, Direction face, int radius) {
        return new Op(type, at, at, face, 0, radius, false, null, List.of(), true);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeEnum(type).writeBlockPos(a).writeBlockPos(b).writeEnum(face);
        buf.writeVarInt(amount).writeVarInt(radius).writeBoolean(alt);
        writeBox(buf, selection);
        buf.writeCollection(palette, (f, s) -> f.writeVarInt(Block.getId(s)));
        buf.writeBoolean(erase);
    }

    public static Op read(FriendlyByteBuf buf) {
        return new Op(buf.readEnum(Type.class), buf.readBlockPos(), buf.readBlockPos(), buf.readEnum(Direction.class),
                buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), readBox(buf),
                buf.readCollection(n -> new ArrayList<>(Math.min(n, MAX_PALETTE)), f -> Block.stateById(f.readVarInt())), buf.readBoolean());
    }

    public static void writeBox(FriendlyByteBuf buf, @Nullable BoundingBox b) {
        buf.writeBoolean(b != null);
        if (b != null) buf.writeBlockPos(new BlockPos(b.minX(), b.minY(), b.minZ())).writeBlockPos(new BlockPos(b.maxX(), b.maxY(), b.maxZ()));
    }

    @Nullable
    public static BoundingBox readBox(FriendlyByteBuf buf) {
        return buf.readBoolean() ? BoundingBox.fromCorners(buf.readBlockPos(), buf.readBlockPos()) : null;
    }

    /** The second mode of sprout and well: not what the brush covers, but the whole face, everything flush with the block that was grabbed. */
    public boolean whole() {
        return alt && (type == Type.SPROUT || type == Type.WELL);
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
            // Paint is on the surface; everything else shapes whole columns, and half a column would be left hanging.
            if (type == Type.MOSS ? a.distToCenterSqr(x + 0.5, y + 0.5, z + 0.5) <= (radius + 0.5) * (radius + 0.5) : inBrush(x, z)) gone.add(k);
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
        var out = new BlockMap();
        if (erase) {
            rub(v, out);
            return out;
        }
        switch (type) {
            case MOSS -> paint(v, out);
            case SPROUT, WELL -> pull(v, out);
            case RIVER -> river(v, out);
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

    private void land(View v, BlockMap out) {
        var r = reach();
        var p = new Patch(v, r.minX(), r.minZ(), r.maxX(), r.maxZ(), type == Type.WIND ? 3 : 1, a.getY());
        boolean sel = usesSelection();
        int from = Terrain.surface(v, a.getX(), a.getZ(), a.getY()), to = type == Type.SLOPE ? Terrain.surface(v, b.getX(), b.getZ(), b.getY()) : 0;
        if (from == Terrain.NONE || to == Terrain.NONE) return;
        double[] soft = p.now;
        if (type == Type.WIND) for (int k = 0; k < Math.max(1, amount); k++) soft = HeightMath.smooth(soft, p.w, p.d);
        long seed = a.asLong() * 31 + radius;
        for (int i = 0; i < p.now.length; i++) {
            int x = p.x(i), z = p.z(i);
            if (p.old[i] == Terrain.NONE || x < r.minX() || x > r.maxX() || z < r.minZ() || z > r.maxZ()) continue;
            switch (type) {
                case PLAIN -> {
                    if (!sel && !inBrush(x, z)) continue;
                    p.now[i] = a.getY();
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
                    double top = HeightMath.mountain(x - a.getX(), z - a.getZ(), sel ? Math.min(r.getXSpan(), r.getZSpan()) / 2.0 : radius, amount, seed);
                    p.now[i] = p.old[i] + top;
                }
                default -> { }
            }
            p.in[i] = true;
        }
        settle(v, out, p, type == Type.MOUNTAIN);
    }

    /** Turns new heights into block changes, keeping the skin of the ground on top. */
    private static void settle(View v, BlockMap out, Patch p, boolean rocky) {
        int[] h = new int[p.now.length];
        for (int i = 0; i < h.length; i++)
            h[i] = p.old[i] == Terrain.NONE ? Terrain.NONE : p.in[i] ? Mth.clamp((int) Math.round(p.now[i]), v.minY(), v.maxY()) : p.old[i];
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
        Terrain.clearGrowth(v, out, x, old, z);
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

    private void paint(View v, BlockMap out) {
        if (palette.isEmpty()) return;
        boolean sel = selection != null && selection.isInside(a);
        var r = sel ? selection : new BoundingBox(a.getX() - radius, a.getY() - radius, a.getZ() - radius, a.getX() + radius, a.getY() + radius, a.getZ() + radius);
        for (int x = r.minX(); x <= r.maxX(); x++)
            for (int z = r.minZ(); z <= r.maxZ(); z++) {
                if (!v.loaded(x, z)) continue;
                for (int y = Math.max(r.minY(), v.minY()); y <= Math.min(r.maxY(), v.maxY()); y++) {
                    if (!sel && a.distToCenterSqr(x + 0.5, y + 0.5, z + 0.5) > (radius + 0.5) * (radius + 0.5)) continue;
                    var s = v.get(x, y, z);
                    if (!Terrain.isGround(s) || !exposed(v, x, y, z)) continue;
                    var pick = palette.get((int) (HeightMath.noise(x * 0.71 + y * 0.37, z * 0.71 - y * 0.29, 977) * 7919) % palette.size());
                    if (s != pick) out.put(x, y, z, pick, false);
                }
            }
    }

    private static boolean exposed(View v, int x, int y, int z) {
        for (var d : Direction.values()) if (!v.get(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()).canOcclude()) return true;
        return false;
    }

    // ---- river

    private void river(View v, BlockMap out) {
        double length = Math.sqrt(a.distSqr(b)), width = Math.max(1, radius);
        int depth = Math.max(1, amount), pad = (int) Math.ceil(width * 3.2) + 2;
        int from = Terrain.surface(v, a.getX(), a.getZ(), a.getY()), to = Terrain.surface(v, b.getX(), b.getZ(), b.getY());
        if (from == Terrain.NONE || to == Terrain.NONE) return;
        int water = Math.min(from, to) - 1;
        long seed = a.asLong() ^ b.asLong();
        double ux = length == 0 ? 1 : (b.getX() - a.getX()) / length, uz = length == 0 ? 0 : (b.getZ() - a.getZ()) / length;
        // A path of points close together; each column takes the nearest one.
        int steps = Math.max(1, (int) Math.ceil(length));
        double[] px = new double[steps + 1], pz = new double[steps + 1];
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps, off = HeightMath.meander(t, length, width, seed);
            px[i] = Mth.lerp(t, a.getX(), b.getX()) - uz * off;
            pz[i] = Mth.lerp(t, a.getZ(), b.getZ()) + ux * off;
        }
        var p = new Patch(v, Math.min(a.getX(), b.getX()) - pad, Math.min(a.getZ(), b.getZ()) - pad, Math.max(a.getX(), b.getX()) + pad, Math.max(a.getZ(), b.getZ()) + pad, 1, a.getY());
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
