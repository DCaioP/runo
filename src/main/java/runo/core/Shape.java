package runo.core;

import java.util.BitSet;

/** What the compass draws, as plain numbers, so the shapes can be tested without a game running. Everything is told from the point where the drawing began. */
public final class Shape {
    /** In the order of the fan and of the words {@code runo.mode.compass.N}. */
    public enum Kind {
        LINE, WALL, FLOOR, BOX, DISC, TOWER, DOME, SPHERE, CONE, SHEET;

        /** Drawn around a centre: the other point says how far the edge is. */
        public boolean round() {
            return ordinal() >= DISC.ordinal() && this != SHEET;
        }

        /** Goes from point to point, along a line or, for a sheet, along two. */
        public boolean strung() {
            return this == LINE || this == WALL || this == SHEET;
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

    /** The same, with how far along a line it is, from 0 to 1. */
    public interface Part {
        void at(int x, int y, int z, double part);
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
        if (k == Kind.LINE || k == Kind.SHEET) { // of a sheet there is only the first line yet
            line(dx, dy, dz, k == Kind.SHEET ? 0 : hangs ? -high : high, thick, out);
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

    /**
     * The middle of a line that goes through many points, {@code {x, z, height}} at each step.
     *
     * @param points the same three of each
     * @param bend   how far the middle of each span is from straight, and below zero when it hangs
     */
    public static Curve.Run trace(java.util.List<double[]> points, int bend, Line how) {
        boolean loop = how.loop() && points.size() > 2;
        var r = Curve.run(points, how.straight() || points.size() == 2, loop);
        if (bend == 0) return r;
        var gone = Curve.gone(r.line());
        var out = new java.util.ArrayList<double[]>();
        int n = r.line().size(), spans = points.size() - (loop ? 0 : 1);
        for (int s = 0, k = 0; s < spans; s++) {
            int from = r.at()[s], to = s + 1 < points.size() ? r.at()[s + 1] : n - 1;
            for (; k < n && (k <= to || s == spans - 1); k++) {
                double t = to > from ? Math.min(1, (gone[k] - gone[from]) / (gone[to] - gone[from])) : 0;
                var q = r.line().get(k);
                out.add(new double[]{q[0], q[1], q[2] + bend * 4 * t * (1 - t)});
            }
        }
        return new Curve.Run(out, r.at());
    }

    /** Every block of a line, or of a wall, that goes through many points. They are told from the one it began at, as {@code {x, z, height}}. */
    public static void chain(Kind k, java.util.List<double[]> points, int high, int thick, boolean hangs, Line how, Part out) {
        boolean wall = k == Kind.WALL, loop = how.loop() && points.size() > 2;
        var way = trace(points, wall ? 0 : hangs ? -high : high, how);
        var line = way.line();
        var marked = new BitSet();
        for (int i : way.at()) marked.set(i);
        // Which blocks it passes, one after the other: where it steps from one to the next across a corner, the one it only grazed is left out.
        var all = new java.util.ArrayList<int[]>();
        var gone = new java.util.ArrayList<double[]>(); // where the line comes into each, and where it leaves
        double run = 0;
        for (int i = 0; i < line.size(); i++) {
            var q = line.get(i);
            if (i > 0) {
                var b = line.get(i - 1);
                run += wall ? Math.hypot(q[0] - b[0], q[1] - b[1]) : Curve.far(b, q);
                int more = (int) Math.ceil(Curve.far(b, q)); // a deep bend goes down fast
                for (int s = 1; s < more; s++) step(all, gone, wall, new double[]{b[0] + (q[0] - b[0]) * s / more, b[1] + (q[1] - b[1]) * s / more, b[2] + (q[2] - b[2]) * s / more}, run, false);
            }
            step(all, gone, wall, q, run, marked.get(i));
        }
        var seen = new java.util.HashSet<Long>();
        double r = (Math.max(1, thick) - 1) / 2.0 + 0.5;
        int pad = (int) r;
        if (!wall) {
            for (int i = 0; i < all.size() && seen.size() < MOST; i++) {
                double at = (gone.get(i)[0] + gone.get(i)[1]) / 2, part = i == 0 ? 0 : i == all.size() - 1 ? 1 : at / run;
                if (!how.on(at, run, loop)) continue;
                var c = all.get(i);
                for (int a = -pad; a <= pad; a++)
                    for (int b = -pad; b <= pad; b++)
                        for (int e = -pad; e <= pad; e++) if (a * a + b * b + e * e <= r * r && seen.add(key(c[0] + a, c[1] + b, c[2] + e))) out.at(c[0] + a, c[1] + b, c[2] + e, part);
            }
            return;
        }
        var foot = new java.util.LinkedHashMap<Long, double[]>(); // how high it stands there, and how far along it is
        pad = (int) Math.ceil(r);
        for (int ring = 0; ring <= (thick == 1 ? 0 : pad); ring++) // the middle first: beside it a wall is as high as where it is closest
            for (int i = 0; i < all.size(); i++) {
                double at = (gone.get(i)[0] + gone.get(i)[1]) / 2, part = i == 0 ? 0 : i == all.size() - 1 ? 1 : at / run;
                if (!how.on(at, run, loop)) continue;
                var c = all.get(i);
                for (int a = -ring; a <= ring; a++)
                    for (int e = -ring; e <= ring; e++) if (Math.max(Math.abs(a), Math.abs(e)) == ring && (ring == 0 || a * a + e * e <= r * r)) foot.putIfAbsent(key(c[0] + a, 0, c[2] + e), new double[]{c[1], part});
            }
        int n = 0;
        for (int y = 0; y < Math.max(1, high); y++)
            for (var e : foot.entrySet()) {
                if (n++ >= MOST) return;
                out.at((int) (e.getKey() >> 40) - 4096, (int) e.getValue()[0] + y, (int) (e.getKey() & 0xFFFFF) - 4096, e.getValue()[1]);
            }
    }

    private static long key(int x, int y, int z) {
        return (long) (x + 4096) << 40 | (long) (y + 4096) << 20 | z + 4096;
    }

    private static void step(java.util.List<int[]> all, java.util.List<double[]> gone, boolean wall, double[] q, double run, boolean point) {
        var c = new int[]{(int) Math.round(q[0]), (int) Math.round(q[2]), (int) Math.round(q[1]), point ? 1 : 0};
        int n = all.size();
        var last = n == 0 ? c : all.get(n - 1);
        if (n > 0 && last[0] == c[0] && last[1] == c[1] && last[2] == c[2]) {
            last[3] |= c[3];
            gone.get(n - 1)[1] = run;
            return;
        }
        if (n > 1 && last[3] == 0) {
            var b = all.get(n - 2);
            if (Math.abs(b[0] - c[0]) <= 1 && Math.abs(b[2] - c[2]) <= 1 && Math.abs(b[1] - c[1]) <= (wall ? 0 : 1)) {
                all.remove(n - 1);
                gone.remove(n - 1);
            }
        }
        all.add(c);
        gone.add(new double[]{run, run});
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
