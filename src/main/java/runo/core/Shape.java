package runo.core;

import java.util.BitSet;

/** What the compass draws, as plain numbers, so the shapes can be tested without a game running. Everything is told from the point where the drawing began. */
public final class Shape {
    /** In the order of the fan and of the words {@code runo.mode.compass.N}. */
    public enum Kind {
        LINE, WALL, FLOOR, BOX, DISC, TOWER, DOME, SPHERE, CONE;

        /** Drawn around a centre: the other point says how far the edge is. */
        public boolean round() {
            return ordinal() >= DISC.ordinal();
        }

        /** Stands on the ground: where the land goes down under it, it goes down too. */
        public boolean stands() {
            return this == WALL || this == BOX || this == TOWER;
        }

        public static Kind of(int i) {
            return values()[Math.max(0, Math.min(values().length - 1, i))];
        }
    }

    public interface Cell {
        void at(int x, int y, int z);
    }

    /** Farthest a point can be from the other on each axis, and most blocks there can be. Past that a cover would refuse it anyway. */
    public static final int FAR = 127, MOST = 1 << 18;

    private Shape() {}

    public static int radius(int dx, int dz) {
        return Math.min(Op.MAX_RADIUS, (int) Math.round(Math.hypot(dx, dz)));
    }

    /** How tall it is when nobody said: a dome is half a ball, a ball is as tall as it is wide. */
    public static int natural(Kind k, int radius) {
        return switch (k) {
            case DOME, CONE -> radius + 1;
            case SPHERE -> 2 * radius + 1;
            default -> 0;
        };
    }

    /**
     * Every block of it, from the bottom up.
     *
     * @param dx    where the other point is, from the first one
     * @param high  layers; for a line, how far its middle is from straight
     * @param thick of what the outside is made; 0 fills it
     * @param hangs a line bends down, as a rope, and not up, as an arch
     */
    public static void each(Kind k, int dx, int dy, int dz, int high, int thick, boolean hangs, Cell out) {
        dx = clamp(dx);
        dy = clamp(dy);
        dz = clamp(dz);
        if (k == Kind.LINE) {
            line(dx, dy, dz, hangs ? -high : high, thick, out);
            return;
        }
        int h = Math.max(1, high), r = radius(dx, dz), t = Math.max(1, thick);
        if (k == Kind.WALL) {
            wall(dx, dy, dz, h, t, out);
            return;
        }
        int x0 = k.round() ? -r : Math.min(0, dx), x1 = k.round() ? r : Math.max(0, dx), z0 = k.round() ? -r : Math.min(0, dz), z1 = k.round() ? r : Math.max(0, dz);
        // One empty cell on every side, for the edge to know that it is one.
        int w = x1 - x0 + 3, d = z1 - z0 + 3, area = w * d;
        boolean closes = k == Kind.DOME || k == Kind.SPHERE || k == Kind.CONE;
        var full = new BitSet(area * (h + 2));
        for (int y = 0; y < h; y++)
            for (int z = z0; z <= z1; z++)
                for (int x = x0; x <= x1; x++) if (!k.round() || in(k, x, y, z, r, h)) full.set((y + 1) * area + (z - z0 + 1) * w + x - x0 + 1);
        var left = full;
        if (thick > 0) {
            var core = (BitSet) full.clone();
            for (int i = 0; i < thick && !core.isEmpty(); i++) {
                var next = new BitSet(core.size());
                for (int c = core.nextSetBit(0); c >= 0; c = core.nextSetBit(c + 1)) {
                    boolean deep = core.get(c - 1) && core.get(c + 1) && core.get(c - w) && core.get(c + w);
                    // A tower is a pipe; a dome closes on top; only a ball closes below as well.
                    if (deep && closes) deep = core.get(c + area) && (core.get(c - area) || k != Kind.SPHERE && c < 2 * area);
                    if (deep) next.set(c);
                }
                core = next;
            }
            left = (BitSet) full.clone();
            left.andNot(core);
        }
        int n = 0;
        for (int c = left.nextSetBit(0); c >= 0 && n < MOST; c = left.nextSetBit(c + 1), n++) out.at(c % w - 1 + x0, c / area - 1, c % area / w - 1 + z0);
    }

    private static int clamp(int v) {
        return Math.max(-FAR, Math.min(FAR, v));
    }

    private static boolean in(Kind k, int x, int y, int z, int r, int h) {
        double d = x * x + z * z, edge = r + 0.5;
        return switch (k) {
            case DOME -> d / (edge * edge) + y * y / ((h - 0.5) * (h - 0.5)) <= 1;
            case SPHERE -> {
                double up = y - (h - 1) / 2.0;
                yield d / (edge * edge) + up * up / (h * h / 4.0) <= 1;
            }
            case CONE -> {
                double at = edge * (1 - (double) y / h);
                yield d <= at * at || d == 0;
            }
            default -> d <= edge * edge;
        };
    }

    private static void line(int dx, int dy, int dz, int bend, int thick, Cell out) {
        double r = (Math.max(1, thick) - 1) / 2.0 + 0.5;
        int reach = (int) r, steps = Math.max(1, 2 * (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) + 2 * Math.abs(bend)));
        if (bend == 0) steps = Math.max(1, Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)))); // one block for each step of its longest side
        var seen = new java.util.HashSet<Long>();
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            int x = (int) Math.round(dx * t), y = (int) Math.round(dy * t + bend * 4 * t * (1 - t)), z = (int) Math.round(dz * t);
            for (int a = -reach; a <= reach; a++)
                for (int b = -reach; b <= reach; b++)
                    for (int c = -reach; c <= reach; c++)
                        if (a * a + b * b + c * c <= r * r && seen.add((long) (x + a + 1024) << 40 | (long) (y + b + 1024) << 20 | z + c + 1024)) out.at(x + a, y + b, z + c);
        }
    }

    /** Its foot goes from one point to the other, also when one is higher. */
    private static void wall(int dx, int dy, int dz, int high, int thick, Cell out) {
        double r = (thick - 1) / 2.0 + 0.5;
        int pad = (int) Math.ceil(r), steps = Math.max(Math.abs(dx), Math.abs(dz)), n = 0;
        var foot = new java.util.TreeMap<Long, Integer>();
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : (double) i / steps;
            int x = (int) Math.round(dx * t), z = (int) Math.round(dz * t), y = (int) Math.round(dy * t);
            for (int a = -pad; a <= pad; a++)
                for (int c = -pad; c <= pad; c++) {
                    if (thick == 1 ? a != 0 || c != 0 : a * a + c * c > r * r) continue;
                    foot.putIfAbsent((long) (x + a + 1024) << 20 | z + c + 1024, y);
                }
        }
        for (int y = 0; y < high; y++)
            for (var e : foot.entrySet()) {
                if (n++ >= MOST) return;
                out.at((int) (e.getKey() >> 20) - 1024, e.getValue() + y, (int) (e.getKey() & 0xFFFFF) - 1024);
            }
    }
}
