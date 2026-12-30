package runo.client;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A flat patch of blocks lit up as one thing: the face that would move. It is worked out once, in rows and in the line around it, because a
 * whole wall is thousands of blocks and is drawn at every frame.
 */
final class Side {
    private static final double OFF = 0.02;

    final int blocks;
    private final Direction face;
    private final double plane;
    private final List<AABB> rows = new ArrayList<>();
    private final List<Vec3[]> rim = new ArrayList<>();

    Side(List<BlockPos> all, Direction face) {
        this.face = face;
        blocks = all.size();
        var axis = face.getAxis();
        boolean far = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        plane = all.isEmpty() ? 0 : all.get(0).get(axis) + (far ? 1 + OFF : -OFF);
        var in = new LongOpenHashSet();
        for (var p : all) in.add(cell(u(p), w(p)));
        List<int[]> flat = new ArrayList<>(), across = new ArrayList<>(), along = new ArrayList<>();
        for (var p : all) {
            int u = u(p), w = w(p);
            flat.add(new int[]{w, u});
            if (!in.contains(cell(u, w - 1))) across.add(new int[]{w, u});
            if (!in.contains(cell(u, w + 1))) across.add(new int[]{w + 1, u});
            if (!in.contains(cell(u - 1, w))) along.add(new int[]{u, w});
            if (!in.contains(cell(u + 1, w))) along.add(new int[]{u + 1, w});
        }
        for (var r : runs(flat)) rows.add(new AABB(at(r[1], r[0]), at(r[2], r[0] + 1)));
        for (var r : runs(across)) rim.add(new Vec3[]{at(r[1], r[0]), at(r[2], r[0])});
        for (var r : runs(along)) rim.add(new Vec3[]{at(r[0], r[1]), at(r[0], r[2])});
    }

    private int u(BlockPos p) {
        return face.getAxis() == Direction.Axis.X ? p.getZ() : p.getX();
    }

    private int w(BlockPos p) {
        return face.getAxis() == Direction.Axis.Y ? p.getZ() : p.getY();
    }

    private static long cell(int u, int w) {
        return (long) u << 32 | w & 0xFFFFFFFFL;
    }

    private Vec3 at(int u, int w) {
        return switch (face.getAxis()) {
            case X -> new Vec3(plane, w, u);
            case Y -> new Vec3(u, plane, w);
            case Z -> new Vec3(u, w, plane);
        };
    }

    /** Joins the cells of a line that follow each other: the line, where they begin and where they end. */
    private static List<int[]> runs(List<int[]> cells) {
        cells.sort(Comparator.<int[]>comparingInt(c -> c[0]).thenComparingInt(c -> c[1]));
        var out = new ArrayList<int[]>();
        int[] last = null;
        for (var c : cells) {
            if (last != null && last[0] == c[0] && last[2] == c[1]) last[2]++;
            else out.add(last = new int[]{c[0], c[1], c[1] + 1});
        }
        return out;
    }

    /** Only the line around it, and also through what is in front of it. */
    void ring(int rgb, float shown) {
        Light.through(() -> {
            for (var l : rim) {
                float thick = (float) Math.min(0.4, Math.max(0.05, Light.far(l[0]) * 0.0045));
                Light.line(l[0], l[1], thick * 4, Light.fade(rgb, 0.45f * shown));
                Light.line(l[0], l[1], thick, Light.fade(Light.PALE, shown));
            }
        });
    }

    /** @param by how far it has been moved, along its own direction */
    void draw(double by, boolean held, float shown) {
        var go = Vec3.atLowerCornerOf(face.getNormal()).scale(by);
        double t = Light.time();
        Light.through(() -> {
            for (int i = 0; i < rows.size(); i++) {
                float wave = (float) Math.pow(Math.max(0, Math.cos(i * 0.5 - t * 4)), 8); // a light goes over it, row by row
                Light.side(rows.get(i).move(go), face, Light.SOLID, Light.fade(Light.mix(Light.VIOLET, Light.PALE, wave * 0.5f), (held ? 0.2f : 0.14f) * shown + 0.08f * wave * shown));
            }
            for (var l : rim) {
                var a = l[0].add(go);
                var b = l[1].add(go);
                float thick = (float) Math.min(0.4, Math.max(0.05, Light.far(a) * 0.005));
                Light.line(a, b, thick * 2.4f, Light.fade(Light.AMETHYST, 0.4f * shown));
                Light.line(a, b, thick, Light.fade(Light.PALE, shown));
            }
        });
    }
}
