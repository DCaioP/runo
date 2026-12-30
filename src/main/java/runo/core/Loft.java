package runo.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The sheet that is stretched from one line to another: a roof between an eave and a ridge, a hull between a deck and a keel, a sail, a slope. As plain numbers, so
 * it can be tested without a game running; every point is {@code {x, z, height}}.
 */
public final class Loft {
    private static final double STEP = 0.5, EDGE = 1e-6;

    /** From a place of the one line to one of the other. */
    private record Rung(double[] a, double[] b) {}

    private final Shape.Part out;
    private final Map<Long, Boolean> seen = new HashMap<>();
    private int left = Shape.MOST;

    private Loft(Shape.Part out) {
        this.out = out;
    }

    /**
     * Every block of it, as thin as it can be without a hole.
     *
     * @param first  the points of the one line, and {@code second} those of the other, which may be a single one: then it runs to a tip
     * @param bend   how far its middle is from straight: up, or away from its own middle when it goes all around, and below zero the other way
     * @param thick  how many blocks it is thick, on the inside
     * @param how    with curves or corners from point to point, and whether both lines go all around
     * @param out    told of each block and how far it is from the first line, from 0 to 1
     */
    public static void each(List<double[]> first, List<double[]> second, int bend, int thick, Line how, Shape.Part out) {
        if (first.isEmpty() || second.isEmpty()) return;
        var l = new Loft(out);
        boolean loop = how.loop() && first.size() > 2;
        var rungs = rungs(first, second, loop, how);
        l.edge(line(first, loop, how).line(), 0, 0);
        l.edge(line(second, loop, how).line(), 1, 1);
        l.stretch(rungs, loop, bend, Math.max(1, thick));
    }

    /** Both lines, one after the other, of the points of a sheet: the second begins at the step where the point {@link Line#split} is. */
    static Curve.Run lines(List<double[]> points, Line how) {
        boolean loop = how.loop() && how.split() > 2;
        var a = line(points.subList(0, how.split()), loop, how);
        var b = line(points.subList(how.split(), points.size()), loop, how);
        var all = new ArrayList<>(a.line());
        all.addAll(b.line());
        var at = Arrays.copyOf(a.at(), points.size());
        for (int i = 0; i < b.at().length; i++) at[a.at().length + i] = a.line().size() + b.at()[i];
        return new Curve.Run(all, at);
    }

    /** The line through those points, as it is drawn: two of them that belong to a loop go there and come back. */
    static Curve.Run line(List<double[]> points, boolean loop, Line how) {
        var r = Curve.run(points, how.straight() || points.size() == 2, loop && points.size() > 2);
        if (!loop || points.size() != 2) return r;
        var there = new ArrayList<>(r.line());
        for (int i = r.line().size() - 2; i >= 0; i--) there.add(r.line().get(i));
        return new Curve.Run(there, r.at());
    }

    // ---- which place of the one belongs to which of the other

    /**
     * Where both have as many points, each of them belongs to the one with the same number, and what is between goes along. Else a line with curves goes at an even pace, so that the
     * sheet is smooth, and one with corners by what is near, so that it folds as a roof does. The second line may have been drawn the other way round, or begun elsewhere in its loop.
     */
    private static List<Rung> rungs(List<double[]> first, List<double[]> second, boolean loop, Line how) {
        if (second.size() == 1 || first.size() == 1) {
            boolean tip = second.size() == 1;
            var one = tip ? second.get(0) : first.get(0);
            return line(tip ? first : second, loop, how).line().stream().map(q -> tip ? new Rung(q, one) : new Rung(one, q)).toList();
        }
        if (first.size() == second.size()) return paired(first, second, loop, how);
        var a = line(first, loop, how);
        List<Rung> best = null;
        double least = Double.MAX_VALUE;
        for (var other : loop ? turns(second, a.line().get(0)) : List.of(second, back(second))) {
            var b = line(other, loop, how).line();
            var r = how.straight() || first.size() == 2 && second.size() == 2 ? near(thin(a.line()), thin(b)) : even(a.line(), b);
            double far = 0;
            for (var q : r) far += Math.pow(Curve.far(q.a, q.b), 2);
            far /= r.size();
            if (far >= least - EDGE) continue;
            least = far;
            best = r;
        }
        return best;
    }

    private static List<Rung> paired(List<double[]> first, List<double[]> second, boolean loop, Line how) {
        List<double[]> best = second;
        double least = Double.MAX_VALUE;
        for (var other : loop ? turns(second, null) : List.of(second, back(second))) {
            double far = 0;
            for (int i = 0; i < first.size(); i++) far += Math.pow(Curve.far(first.get(i), other.get(i)), 2);
            if (far >= least - EDGE) continue;
            least = far;
            best = other;
        }
        var a = line(first, loop, how);
        var b = line(best, loop, how);
        var out = new ArrayList<Rung>();
        int n = first.size();
        for (int s = 0; s < n - (loop ? 0 : 1); s++) {
            var part = even(part(a, s, n), part(b, s, n));
            out.addAll(s == 0 ? part : part.subList(1, part.size()));
        }
        return out;
    }

    /** Of a line, what is between that point and the next. */
    private static List<double[]> part(Curve.Run r, int s, int n) {
        int from = r.at()[s], to = s + 1 < n ? r.at()[s + 1] : r.line().size() - 1;
        return r.line().subList(Math.min(from, to), Math.max(from, to) + 1);
    }

    private static List<double[]> back(List<double[]> points) {
        var l = new ArrayList<>(points);
        Collections.reverse(l);
        return l;
    }

    /** The same loop begun at each of its points, both ways round; or, for lines that do not go by their points, only at the one that is nearest. */
    private static List<List<double[]>> turns(List<double[]> points, double[] near) {
        var all = new ArrayList<List<double[]>>();
        int only = -1;
        if (near != null) for (int i = 0; i < points.size(); i++) if (only < 0 || Curve.far(points.get(i), near) < Curve.far(points.get(only), near)) only = i;
        for (var way : List.of(points, back(points)))
            for (int i = 0; i < points.size(); i++) {
                if (only >= 0 && way.get(i) != points.get(only)) continue;
                var l = new ArrayList<double[]>(way.subList(i, way.size()));
                l.addAll(way.subList(0, i));
                all.add(l);
            }
        return all;
    }

    /** Both at an even pace. */
    private static List<Rung> even(List<double[]> a, List<double[]> b) {
        double la = Curve.length(a), lb = Curve.length(b);
        int n = Math.max(1, (int) Math.ceil(Math.max(la, lb) / STEP));
        var out = new ArrayList<Rung>(n + 1);
        var ga = Curve.gone(a);
        var gb = Curve.gone(b);
        for (int i = 0; i <= n; i++) out.add(new Rung(on(a, ga, (double) i / n), on(b, gb, (double) i / n)));
        return out;
    }

    private static double[] on(List<double[]> line, double[] gone, double t) {
        double want = t * gone[gone.length - 1];
        int k = Arrays.binarySearch(gone, want);
        if (k < 0) k = -k - 2;
        if (k < 0) return line.get(0);
        if (k >= gone.length - 1) return line.get(gone.length - 1);
        double l = gone[k + 1] - gone[k];
        return mix(line.get(k), line.get(k + 1), l < 1e-9 ? 0 : (want - gone[k]) / l);
    }

    /** By what is near: the way through all pairs, always ahead on one or on both, on which they are closest to each other. */
    private static List<Rung> near(List<double[]> a, List<double[]> b) {
        int n = a.size(), m = b.size();
        var sum = new double[n][m];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < m; j++) {
                double d = Math.pow(Curve.far(a.get(i), b.get(j)), 2);
                double before = i == 0 && j == 0 ? 0 : Math.min(i > 0 && j > 0 ? sum[i - 1][j - 1] + d * 0.5 : Double.MAX_VALUE, Math.min(i > 0 ? sum[i - 1][j] : Double.MAX_VALUE, j > 0 ? sum[i][j - 1] : Double.MAX_VALUE));
                sum[i][j] = before + d;
            }
        var out = new ArrayList<Rung>();
        for (int i = n - 1, j = m - 1; ; ) {
            out.add(new Rung(a.get(i), b.get(j)));
            if (i == 0 && j == 0) break;
            double d = Math.pow(Curve.far(a.get(i), b.get(j)), 2), both = i > 0 && j > 0 ? sum[i - 1][j - 1] + d * 0.5 : Double.MAX_VALUE, one = i > 0 ? sum[i - 1][j] : Double.MAX_VALUE, other = j > 0 ? sum[i][j - 1] : Double.MAX_VALUE;
            if (both <= one && both <= other) {
                i--;
                j--;
            } else if (one <= other) i--;
            else j--;
        }
        Collections.reverse(out);
        return out;
    }

    /** Fewer steps of a line that is long, but its corners stay. */
    private static List<double[]> thin(List<double[]> line) {
        int by = Math.max(2, line.size() / 220);
        var out = new ArrayList<double[]>();
        for (int i = 0; i < line.size(); i++) {
            boolean corner = i == 0 || i == line.size() - 1;
            if (!corner) {
                var p = line.get(i - 1);
                var q = line.get(i);
                var r = line.get(i + 1);
                double dot = 0, lp = Curve.far(p, q), lr = Curve.far(q, r);
                for (int k = 0; k < 3; k++) dot += (q[k] - p[k]) * (r[k] - q[k]);
                corner = lp > 1e-9 && lr > 1e-9 && dot / lp / lr < 0.97;
            }
            if (corner || i % by == 0) out.add(line.get(i));
        }
        return out;
    }

    // ---- from places to blocks

    private void stretch(List<Rung> rungs, boolean loop, int bend, int thick) {
        var up = outside(rungs, loop);
        List<double[]> was = null;
        int n = 1; // a sheet that is bent goes over from the one line to the other in pieces, and all of it in as many
        if (bend != 0) for (var r : rungs) n = Math.max(n, Math.min(96, 4 + (int) Math.ceil((Curve.far(r.a, r.b) + 2 * Math.abs(bend)) / 1.5)));
        for (int i = 0; i < rungs.size(); i++) {
            var q = rungs.get(i);
            var now = new ArrayList<double[]>(n + 1);
            for (int k = 0; k <= n; k++) {
                double t = (double) k / n, high = bend * 4 * t * (1 - t);
                var c = mix(q.a, q.b, t);
                now.add(new double[]{c[0] + up[i][0] * high, c[1] + up[i][1] * high, c[2] + up[i][2] * high, t});
            }
            if (!loop && (i == 0 || i == rungs.size() - 1)) for (int k = 0; k < n; k++) side(now.get(k), now.get(k + 1));
            if (was != null) for (int k = 0; k < n; k++) {
                piece(was.get(k), was.get(k + 1), now.get(k), up[i], thick);
                piece(was.get(k + 1), now.get(k + 1), now.get(k), up[i], thick);
            }
            was = now;
        }
    }

    /** Which way is outside at each of them. Of a sheet it is one way for all, and up if it can be; of what goes all around, away from the middle of it. */
    private static double[][] outside(List<Rung> rungs, boolean loop) {
        var out = new double[rungs.size()][];
        var mid = new double[3];
        var all = new double[3];
        for (int i = 0; i < rungs.size(); i++) {
            var q = rungs.get(i);
            for (int k = 0; k < 3; k++) mid[k] += (q.a[k] + q.b[k]) / 2 / rungs.size();
            if (i == 0) continue;
            var p = rungs.get(i - 1);
            var g = cross(minus(mix(q.a, q.b, 0.5), mix(p.a, p.b, 0.5)), minus(mix(p.b, q.b, 0.5), mix(p.a, q.a, 0.5)));
            for (int k = 0; k < 3; k++) all[k] += g[k];
        }
        unit(all);
        if (all[2] < -0.3) for (int k = 0; k < 3; k++) all[k] = -all[k];
        for (int i = 0; i < out.length; i++) {
            if (!loop) {
                out[i] = all;
                continue;
            }
            var q = rungs.get(i);
            var away = minus(mix(q.a, q.b, 0.5), mid);
            var along = minus(q.b, q.a);
            unit(along);
            double on = dot(away, along);
            for (int k = 0; k < 3; k++) away[k] -= along[k] * on;
            unit(away);
            out[i] = away;
        }
        return out;
    }

    /** Every block on the way of a line. */
    private void edge(List<double[]> line, double from, double to) {
        var gone = Curve.gone(line);
        double all = Math.max(1e-9, gone[gone.length - 1]);
        for (int i = 0; i < line.size(); i++) {
            put(line.get(i), from + (to - from) * gone[i] / all);
            if (i + 1 == line.size()) break;
            int n = (int) Math.ceil(Curve.far(line.get(i), line.get(i + 1)) * 2);
            for (int k = 1; k < n; k++) put(mix(line.get(i), line.get(i + 1), (double) k / n), from + (to - from) * (gone[i] + (gone[i + 1] - gone[i]) * k / n) / all);
        }
    }

    /** One block for every step from there to there, the same ones the sheet has where it ends: at a corner that is narrower than a block it would fall apart without them. */
    private void side(double[] a, double[] b) {
        int main = 0;
        for (int k = 1; k < 3; k++) if (Math.abs(b[k] - a[k]) > Math.abs(b[main] - a[main])) main = k;
        double all = b[main] - a[main];
        if (Math.abs(all) < EDGE) return;
        for (int at = (int) Math.ceil(Math.min(a[main], b[main]) - EDGE); at <= Math.max(a[main], b[main]) + EDGE; at++) {
            double t = Math.min(1, Math.max(0, (at - a[main]) / all));
            put(mix(a, b, t), a[3] + (b[3] - a[3]) * t);
        }
    }

    private void put(double[] at, double part) {
        put(round(at[0]), round(at[1]), round(at[2]), part);
    }

    private void put(int x, int z, int y, double part) {
        if (left > 0 && seen.put((long) (x + 4096) << 40 | (long) (y + 4096) << 20 | z + 4096, true) == null) {
            left--;
            out.at(x, y, z, part);
        }
    }

    /**
     * One flat piece. Whoever goes from the middle of a block to the middle of the next and crosses it on the way finds one of the two taken: the nearer one. So there is no way through,
     * and nothing in it that is not needed for that.
     */
    private void piece(double[] a, double[] b, double[] c, double[] up, int thick) {
        var g = cross(minus(b, a), minus(c, a));
        double big = Math.sqrt(dot(g, g));
        if (big < 1e-9) return;
        int main = Math.abs(g[2]) >= Math.abs(g[0]) - EDGE && Math.abs(g[2]) >= Math.abs(g[1]) - EDGE ? 2 : Math.abs(g[0]) >= Math.abs(g[1]) - EDGE ? 0 : 1;
        int in = (dot(g, up) >= 0 ? -1 : 1) * (g[main] >= 0 ? 1 : -1);
        for (int k = 0; k < 3; k++) {
            if (Math.abs(g[k]) < 1e-9 * Math.max(1, big)) continue; // looked at from its side
            int u = (k + 1) % 3, w = (k + 2) % 3;
            int u0 = (int) Math.ceil(Math.min(a[u], Math.min(b[u], c[u])) - EDGE), u1 = (int) Math.floor(Math.max(a[u], Math.max(b[u], c[u])) + EDGE);
            int w0 = (int) Math.ceil(Math.min(a[w], Math.min(b[w], c[w])) - EDGE), w1 = (int) Math.floor(Math.max(a[w], Math.max(b[w], c[w])) + EDGE);
            for (int i = u0; i <= u1; i++)
                for (int j = w0; j <= w1; j++) {
                    double ta = area(b, c, i, j, u, w) / g[k], tb = area(c, a, i, j, u, w) / g[k], tc = 1 - ta - tb;
                    if (ta < -EDGE || tb < -EDGE || tc < -EDGE) continue;
                    var at = new int[3];
                    at[u] = i;
                    at[w] = j;
                    at[k] = round(ta * a[k] + tb * b[k] + tc * c[k]);
                    double part = ta * a[3] + tb * b[3] + tc * c[3];
                    for (int t = 0; t < thick; t++) {
                        put(at[0], at[1], at[2], part);
                        at[main] += in;
                    }
                }
        }
    }

    /** To the nearest block, and right between two of them always to the same one, whichever piece asks: or both would be there. */
    private static int round(double v) {
        return (int) Math.ceil(v - 0.5 - EDGE);
    }

    private static double area(double[] p, double[] q, double i, double j, int u, int w) {
        return (p[u] - i) * (q[w] - j) - (p[w] - j) * (q[u] - i);
    }

    // ---- numbers in threes

    private static double[] mix(double[] a, double[] b, double t) {
        return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    private static double[] minus(double[] a, double[] b) {
        return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static void unit(double[] a) {
        double l = Math.sqrt(dot(a, a));
        for (int k = 0; k < 3; k++) a[k] = l < 1e-9 ? 0 : a[k] / l;
    }
}
