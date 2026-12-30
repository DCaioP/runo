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

    /** How far a line that is walked keeps to what was marked at most, and over how many blocks it is evened out. */
    private static final double SLACK = 1.2, EVEN = 2;

    /** The line somebody walks: through the points, as near as makes no difference, but without the tremble of the hand and with every corner cut a little. Its ends stay where they are. */
    public static List<double[]> walked(List<double[]> points) {
        return soft(through(points), EVEN, SLACK);
    }

    /**
     * Evens a line out. What bends faster than somebody would walk goes away, and a wide bend stays.
     *
     * @param far   over how many blocks to each side
     * @param slack about how far from where it was it may come to be
     */
    public static List<double[]> soft(List<double[]> line, double far, double slack) {
        var p = even(line);
        if (p.size() < 3) return p;
        var out = blur(p, far);
        var back = new ArrayList<double[]>(p.size()); // what it strayed too far goes back, but evened out as well, or the tremble would come back with it
        for (int i = 0; i < p.size(); i++) {
            double dx = p.get(i)[0] - out.get(i)[0], dz = p.get(i)[1] - out.get(i)[1], over = Math.max(0, 1 - slack / Math.max(1e-9, Math.hypot(dx, dz)));
            back.add(new double[]{dx * over, dz * over});
        }
        back = blur(back, far / 2);
        for (int i = 0; i < p.size(); i++) out.set(i, new double[]{out.get(i)[0] + back.get(i)[0], out.get(i)[1] + back.get(i)[1]});
        return out;
    }

    /** Each point becomes the mean of those around it, the near ones counting most. Beyond an end it goes on as if turned around it, so that the end itself does not move. */
    private static ArrayList<double[]> blur(List<double[]> p, double far) {
        int n = p.size(), reach = Math.min(n - 1, (int) Math.ceil(2.5 * far / STEP));
        var out = new ArrayList<double[]>(n);
        for (int i = 0; i < n; i++) {
            double x = 0, z = 0, all = 0;
            for (int k = -reach; k <= reach; k++) {
                int j = i + k, in = j < 0 ? -j : j >= n ? 2 * (n - 1) - j : j;
                var q = p.get(in);
                var end = p.get(j < 0 ? 0 : n - 1);
                double share = Math.exp(-0.5 * Math.pow(k * STEP / far, 2));
                x += share * (in == j ? q[0] : 2 * end[0] - q[0]);
                z += share * (in == j ? q[1] : 2 * end[1] - q[1]);
                all += share;
            }
            out.add(new double[]{x / all, z / all});
        }
        return out;
    }

    /** The same line with its steps all of one length. */
    private static List<double[]> even(List<double[]> line) {
        double all = length(line);
        int n = (int) Math.round(all / STEP);
        if (line.size() < 2 || n < 1) return line;
        var out = new ArrayList<double[]>(n + 1);
        double gone = 0;
        int k = 0;
        for (int i = 0; i <= n; i++) {
            double want = all * i / n;
            while (k < line.size() - 2 && gone + far(line.get(k), line.get(k + 1)) < want) gone += far(line.get(k), line.get(++k));
            double l = far(line.get(k), line.get(k + 1)), t = l < 1e-9 ? 0 : Math.min(1, (want - gone) / l);
            out.add(new double[]{line.get(k)[0] + (line.get(k + 1)[0] - line.get(k)[0]) * t, line.get(k)[1] + (line.get(k + 1)[1] - line.get(k)[1]) * t});
        }
        return out;
    }

    /**
     * How high a floor is that goes from one end to the other over nothing, so far along it. Where one end is only a little higher all of it is as high as that one,
     * and comes down at the other: a single step in the middle of a bridge is a thing to stumble over. More than that is one long slope.
     */
    public static double floor(double from, double to, double gone, double all) {
        double rise = Math.abs(to - from), ramp = rise <= 2 ? Math.min(all, 4 * rise) : all, low = from < to ? gone : all - gone;
        return ramp < 1e-9 ? to : Math.min(from, to) + rise * Math.min(1, low / ramp);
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
