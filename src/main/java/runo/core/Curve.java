package runo.core;

import java.util.ArrayList;
import java.util.List;

/** The line a trail follows, as plain numbers, so it can be tested without a game running. */
public final class Curve {
    /** Blocks from one step of the line to the next. */
    public static final double STEP = 0.5;

    private Curve() {}

    /** A line and where on it each of the points is that it was made from: at which of its steps. */
    public record Run(List<double[]> line, int[] at) {}

    /** A line that goes through every point, {@code {x, z}} each or with a height after them, without a corner in any and without swinging wide before them. */
    public static List<double[]> through(List<double[]> points) {
        return run(points, false, false).line;
    }

    /** The same, or with corners; and with {@code loop} from the last one back to the first, which is then there twice. */
    public static Run run(List<double[]> points, boolean straight, boolean loop) {
        var p = new ArrayList<double[]>();
        var which = new int[points.size()];
        for (int i = 0; i < which.length; i++) {
            if (p.isEmpty() || far(p.get(p.size() - 1), points.get(i)) > 0.5) p.add(points.get(i));
            which[i] = p.size() - 1;
        }
        if (loop) while (p.size() > 1 && far(p.get(0), p.get(p.size() - 1)) <= 0.5) p.remove(p.size() - 1);
        int m = p.size();
        loop &= m > 2;
        var out = new ArrayList<double[]>();
        var at = new int[which.length];
        if (m == 0) return new Run(out, at);
        var ends = new int[m];
        out.add(p.get(0));
        for (int i = 0; i + 1 < m + (loop ? 1 : 0); i++) {
            var b = p.get(i);
            var c = p.get((i + 1) % m);
            int n = Math.max(1, (int) Math.ceil(far(b, c) * (straight ? 1 : 1.2) / STEP));
            if (straight) for (int k = 1; k <= n; k++) out.add(lerp(b, c, (double) k / n));
            else {
                var a = i > 0 ? p.get(i - 1) : loop ? p.get(m - 1) : lerp(b, c, -1);
                var d = i + 2 < m ? p.get(i + 2) : loop ? p.get((i + 2) % m) : lerp(b, c, 2);
                // Centripetal: the time between two points is the root of how far apart they are.
                double t1 = Math.sqrt(far(a, b)), t2 = t1 + Math.sqrt(far(b, c)), t3 = t2 + Math.sqrt(far(c, d));
                for (int k = 1; k <= n; k++) {
                    double t = t1 + (t2 - t1) * k / n;
                    var q = new double[b.length];
                    for (int j = 0; j < q.length; j++) {
                        double a1 = mix(a[j], b[j], 0, t1, t), a2 = mix(b[j], c[j], t1, t2, t), a3 = mix(c[j], d[j], t2, t3, t);
                        q[j] = mix(mix(a1, a2, 0, t2, t), mix(a2, a3, t1, t3, t), t1, t2, t);
                    }
                    out.add(q);
                }
            }
            if (i + 1 < m) ends[i + 1] = out.size() - 1;
        }
        for (int i = 0; i < at.length; i++) at[i] = ends[Math.min(which[i], m - 1)];
        return new Run(out, at);
    }

    private static double[] lerp(double[] a, double[] b, double t) {
        var q = new double[a.length];
        for (int j = 0; j < q.length; j++) q[j] = a[j] + (b[j] - a[j]) * t;
        return q;
    }

    /** How far a line that is walked keeps to what was marked at most, and over how many blocks it is evened out. */
    private static final double SLACK = 1.2, EVEN = 2;

    /** The line somebody walks: through the points, as near as makes no difference, but without the tremble of the hand and with every corner cut a little. Its ends stay where they are. */
    public static List<double[]> walked(List<double[]> points) {
        return walked(points, false).line;
    }

    public static Run walked(List<double[]> points, boolean loop) {
        var r = run(points, false, loop);
        var line = soft(r.line, EVEN, SLACK, loop && points.size() > 2);
        // Its steps are all of one length now: each point is as far along it as it was.
        double all = length(r.line), gone = 0;
        var at = new int[r.at.length];
        for (int i = 0, k = 0; i < at.length; i++) {
            for (; k < r.at[i]; k++) gone += far(r.line.get(k), r.line.get(k + 1));
            at[i] = all < 1e-9 ? 0 : (int) Math.round(gone / all * (line.size() - 1));
        }
        return new Run(line, at);
    }

    /**
     * Evens a line out. What bends faster than somebody would walk goes away, and a wide bend stays.
     *
     * @param far   over how many blocks to each side
     * @param slack about how far from where it was it may come to be
     */
    public static List<double[]> soft(List<double[]> line, double far, double slack) {
        return soft(line, far, slack, false);
    }

    private static List<double[]> soft(List<double[]> line, double far, double slack, boolean loop) {
        var p = even(line);
        if (p.size() < 3) return p;
        var out = blur(p, far, loop);
        var back = new ArrayList<double[]>(p.size()); // what it strayed too far goes back, but evened out as well, or the tremble would come back with it
        for (int i = 0; i < p.size(); i++) {
            double dx = p.get(i)[0] - out.get(i)[0], dz = p.get(i)[1] - out.get(i)[1], over = Math.max(0, 1 - slack / Math.max(1e-9, Math.hypot(dx, dz)));
            back.add(new double[]{dx * over, dz * over});
        }
        back = blur(back, far / 2, loop);
        for (int i = 0; i < p.size(); i++) out.set(i, new double[]{out.get(i)[0] + back.get(i)[0], out.get(i)[1] + back.get(i)[1]});
        return out;
    }

    /** Each point becomes the mean of those around it, the near ones counting most. Beyond an end it goes on as if turned around it, so that the end itself does not move; a loop has none. */
    private static ArrayList<double[]> blur(List<double[]> p, double far, boolean loop) {
        int n = p.size(), reach = Math.min(loop ? (n - 1) / 2 : n - 1, (int) Math.ceil(2.5 * far / STEP));
        var out = new ArrayList<double[]>(n);
        for (int i = 0; i < n; i++) {
            double x = 0, z = 0, all = 0;
            for (int k = -reach; k <= reach; k++) {
                int j = i + k, in = loop ? Math.floorMod(j, n - 1) : j < 0 ? -j : j >= n ? 2 * (n - 1) - j : j;
                var q = p.get(in);
                var end = p.get(j < 0 ? 0 : n - 1);
                boolean turned = !loop && in != j;
                double share = Math.exp(-0.5 * Math.pow(k * STEP / far, 2));
                x += share * (turned ? 2 * end[0] - q[0] : q[0]);
                z += share * (turned ? 2 * end[1] - q[1] : q[1]);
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
        double l = Math.hypot(a[0] - b[0], a[1] - b[1]);
        return a.length > 2 ? Math.hypot(l, a[2] - b[2]) : l;
    }

    /** How far along it each step of a line is. */
    public static double[] gone(List<double[]> line) {
        var out = new double[line.size()];
        for (int i = 1; i < out.length; i++) out[i] = out[i - 1] + far(line.get(i - 1), line.get(i));
        return out;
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
        return eased(line, h, steep);
    }

    /** Halfway between the lowest way over those heights and the highest one under them that climb no faster than that. */
    public static double[] eased(List<double[]> line, double[] high, double steep) {
        int n = high.length;
        double[] h = new double[n], over = high.clone(), under = high.clone();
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

    /** What makes heights of a line that has two ends makes them of a loop too, three times around: what comes out in the middle knows of no end. */
    public static double[] around(List<double[]> line, double[] high, boolean loop, java.util.function.BiFunction<List<double[]>, double[], double[]> how) {
        int n = high.length - 1;
        if (!loop || n < 2) return how.apply(line, high);
        var l = new ArrayList<double[]>(3 * n + 1);
        var h = new double[3 * n + 1];
        for (int i = 0; i < h.length; i++) {
            l.add(line.get(i % n));
            h[i] = high[i % n];
        }
        var out = java.util.Arrays.copyOfRange(how.apply(l, h), n, 2 * n + 1);
        out[n] = out[0];
        return out;
    }

    /**
     * Heights that pass through some that are given and are level in the crest and in the hollow, so that nothing swings over them.
     *
     * @param at   how far along the line each of those is, in order, and {@code high} how high
     * @param all  how long a loop is, that comes back to the first; 0 for a line, which stays as high as its ends beyond them
     * @param flat with corners in them instead
     */
    public static double[] pass(double[] at, double[] high, double[] gone, double all, boolean flat) {
        int n = at.length, spans = all > 0 ? n : n - 1;
        var out = new double[gone.length];
        if (n == 1) {
            java.util.Arrays.fill(out, high[0]);
            return out;
        }
        double[] slope = new double[spans], tilt = new double[n];
        for (int i = 0; i < spans; i++) slope[i] = (high[(i + 1) % n] - high[i]) / Math.max(1e-6, wide(at, i, all));
        for (int i = 0; i < n; i++) {
            double a = i > 0 ? slope[i - 1] : all > 0 ? slope[spans - 1] : slope[0], b = i < spans ? slope[i] : slope[spans - 1];
            tilt[i] = a * b <= 0 ? 0 : 2 * a * b / (a + b);
        }
        for (int k = 0; k < out.length; k++) {
            double g = gone[k];
            if (all > 0) g = at[0] + ((g - at[0]) % all + all) % all;
            int i = 0;
            while (i < spans - 1 && g > at[i + 1]) i++;
            double w = Math.max(1e-6, wide(at, i, all)), t = Math.max(0, Math.min(1, (g - at[i]) / w)), a = high[i], b = high[(i + 1) % n];
            if (flat) out[k] = a + (b - a) * t;
            else {
                double t2 = t * t, t3 = t2 * t;
                out[k] = (2 * t3 - 3 * t2 + 1) * a + (t3 - 2 * t2 + t) * w * tilt[i] + (3 * t2 - 2 * t3) * b + (t3 - t2) * w * tilt[(i + 1) % n];
            }
        }
        return out;
    }

    private static double wide(double[] at, int i, double all) {
        return i + 1 < at.length ? at[i + 1] - at[i] : all - at[i] + at[0];
    }
}
