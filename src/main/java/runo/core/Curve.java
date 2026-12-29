package runo.core;

import java.util.ArrayList;
import java.util.List;

/** The line a trail follows, as plain numbers, so it can be tested without a game running. */
public final class Curve {
    /** Blocks from one step of the line to the next. */
    public static final double STEP = 0.5;

    private Curve() {}

    /** A line that goes through every point, {@code {x, z}} each, without a corner in any and without swinging wide before them. */
    public static List<double[]> through(List<double[]> points) {
        var p = new ArrayList<double[]>();
        for (var q : points) if (p.isEmpty() || far(p.get(p.size() - 1), q) > 0.5) p.add(q);
        var out = new ArrayList<double[]>();
        if (p.isEmpty()) return out;
        out.add(p.get(0));
        for (int i = 0; i + 1 < p.size(); i++) {
            var b = p.get(i);
            var c = p.get(i + 1);
            var a = i > 0 ? p.get(i - 1) : new double[]{2 * b[0] - c[0], 2 * b[1] - c[1]};
            var d = i + 2 < p.size() ? p.get(i + 2) : new double[]{2 * c[0] - b[0], 2 * c[1] - b[1]};
            // Centripetal: the time between two points is the root of how far apart they are.
            double t1 = Math.sqrt(far(a, b)), t2 = t1 + Math.sqrt(far(b, c)), t3 = t2 + Math.sqrt(far(c, d));
            int n = Math.max(1, (int) Math.ceil(far(b, c) * 1.2 / STEP));
            for (int k = 1; k <= n; k++) {
                double t = t1 + (t2 - t1) * k / n;
                var q = new double[2];
                for (int j = 0; j < 2; j++) {
                    double a1 = mix(a[j], b[j], 0, t1, t), a2 = mix(b[j], c[j], t1, t2, t), a3 = mix(c[j], d[j], t2, t3, t);
                    q[j] = mix(mix(a1, a2, 0, t2, t), mix(a2, a3, t1, t3, t), t1, t2, t);
                }
                out.add(q);
            }
        }
        return out;
    }

    private static double mix(double a, double b, double from, double to, double t) {
        return to - from < 1e-9 ? b : a + (b - a) * (t - from) / (to - from);
    }

    public static double far(double[] a, double[] b) {
        return Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    public static double length(List<double[]> line) {
        double l = 0;
        for (int i = 1; i < line.size(); i++) l += far(line.get(i - 1), line.get(i));
        return l;
    }

    /**
     * How high a way goes over the land it crosses: it follows it without its bumps, and never climbs faster than {@code steep} blocks a block. It begins and ends on the ground.
     *
     * @param line its steps, and {@code land} the height of the ground under each
     */
    public static double[] grade(List<double[]> line, double[] land, double steep) {
        int n = land.length;
        var h = land.clone();
        for (int pass = 0; pass < 3; pass++) {
            var was = h.clone();
            for (int i = 0; i < n; i++) {
                int r = Math.min(7, Math.min(i, n - 1 - i)); // less of it towards the ends, which stay where they are
                double sum = 0;
                for (int k = i - r; k <= i + r; k++) sum += was[k];
                h[i] = sum / (2 * r + 1);
            }
        }
        // Halfway between the lowest way over the land and the highest one under it that climb no faster than that.
        double[] over = h.clone(), under = h.clone();
        for (int i = 1; i < n; i++) {
            double d = steep * far(line.get(i - 1), line.get(i));
            over[i] = Math.max(over[i], over[i - 1] - d);
            under[i] = Math.min(under[i], under[i - 1] + d);
        }
        for (int i = n - 2; i >= 0; i--) {
            double d = steep * far(line.get(i), line.get(i + 1));
            over[i] = Math.max(over[i], over[i + 1] - d);
            under[i] = Math.min(under[i], under[i + 1] + d);
        }
        for (int i = 0; i < n; i++) h[i] = (over[i] + under[i]) / 2;
        return h;
    }
}
