package runo.core;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * Which place of a mold each column of the land gets, along a line that bends as it likes. Most of it goes from the land to the line, so there are no holes in
 * a floor. A post goes the other way, from the line to the land, so there is one and only one of it; and where a fence would only touch itself at the corners,
 * one more column joins it.
 */
final class Cast {
    private static final double NEAR = 1e-6;
    /** How much more it has to go to the other side before it counts as going there. */
    private static final double SLANT = 1.25;

    final int w;
    /** Height of the line beside each column; and how far outside of the way that is, 0 or less in it. */
    final double[] high, off;
    /** The side and the slice of the mold it gets. */
    final int[] side, along;
    /** The step of the line that is closest. */
    final int[] step;
    /** From one end to the other. */
    final double all;
    final Direction[] way;
    private final int more, half, x0, z0;
    private final Mold mold;

    /**
     * @param more columns there are beside its middle that the mold has not, to each side
     * @param loop it ends where it began, and has no ends
     */
    Cast(Mold mold, int more, List<double[]> mid, int pad, int x0, int z0, int w, int d, boolean loop) {
        this.mold = mold;
        this.more = more;
        this.w = w;
        this.x0 = x0;
        this.z0 = z0;
        half = mold.half() + more;
        int n = w * d, last = mid.size() - 2;
        high = new double[n];
        off = new double[n];
        side = new int[n];
        along = new int[n];
        step = new int[n];
        way = new Direction[n];
        var best = new double[n];
        var gone = new double[mid.size()];
        var end = new boolean[n]; // a rail may stop there
        for (int k = 1; k < gone.length; k++) gone[k] = gone[k - 1] + Math.hypot(mid.get(k)[0] - mid.get(k - 1)[0], mid.get(k)[2] - mid.get(k - 1)[2]);
        all = gone[gone.length - 1];
        java.util.Arrays.fill(best, Double.MAX_VALUE);
        java.util.Arrays.fill(off, Double.MAX_VALUE);
        var sides = sides(mid);
        for (int k = 0; k <= last; k++) {
            double[] a = mid.get(k), b = mid.get(k + 1);
            double dx = b[0] - a[0], dz = b[2] - a[2], l = Math.hypot(dx, dz);
            if (l < 1e-9) continue;
            for (int x = Math.max(x0, Mth.floor(Math.min(a[0], b[0])) - pad); x <= Math.min(x0 + w - 1, Mth.ceil(Math.max(a[0], b[0])) + pad); x++)
                for (int z = Math.max(z0, Mth.floor(Math.min(a[2], b[2])) - pad); z <= Math.min(z0 + d - 1, Mth.ceil(Math.max(a[2], b[2])) + pad); z++) {
                    double px = x - a[0], pz = z - a[2], t = (px * dx + pz * dz) / (l * l), in = Mth.clamp(t, 0, 1), far = Mth.square(px - in * dx) + Mth.square(pz - in * dz);
                    int i = (z - z0) * w + x - x0;
                    if (far >= best[i] - NEAR) continue;
                    best[i] = far;
                    high[i] = Mth.lerp(in, a[1], b[1]);
                    step[i] = in > 0.5 ? k + 1 : k;
                    boolean out = !loop && (k == 0 && t < 0 || k == last && t > 1);
                    double right = (pz * dx - px * dz) / l, run = gone[k] + (out ? t : in) * l, s = out ? Math.abs(right) : Math.sqrt(far);
                    off[i] = Math.hypot(Math.max(0, s - half - 0.5 - NEAR), Math.max(0, Math.max(-run, run - all) - 0.5 - NEAR));
                    end[i] = !loop && (run < 2 || run > all - 2);
                    side[i] = (int) Math.signum(right) * Mth.ceil(s - 0.5 - NEAR);
                    along[i] = (int) Math.floorMod(Math.round(run + NEAR), (long) mold.length);
                    way[i] = sides[k];
                }
        }
        for (int i = 0; i < n; i++) if (in(i) && mold.alone(of(i), along[i])) along[i] = mold.calm(of(i));
        rails();
        pens(end);
        posts(mid, gone, loop ? all - 1 : all); // last, for they stand in the rail as it came to be
    }

    /**
     * Which of the four sides of the world a line goes to, from each of its steps to the next. On a slant it stays with the one it had until the other is
     * plainly more: a way that goes right between the two would have its pieces turned now here and now there.
     */
    static Direction[] sides(List<double[]> mid) {
        var out = new Direction[Math.max(1, mid.size() - 1)];
        Direction.Axis axis = null;
        for (int k = 0; k < mid.size() - 1; k++) {
            double dx = mid.get(k + 1)[0] - mid.get(k)[0], dz = mid.get(k + 1)[2] - mid.get(k)[2], x = Math.abs(dx), z = Math.abs(dz);
            if (x + z < 1e-9) {
                out[k] = k == 0 ? Direction.NORTH : out[k - 1];
                continue;
            }
            if (axis == null ? x >= z - NEAR : axis == Direction.Axis.X ? z <= x * SLANT : x > z * SLANT) axis = Direction.Axis.X;
            else axis = Direction.Axis.Z;
            out[k] = axis == Direction.Axis.X ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
        }
        return out;
    }

    boolean in(int i) {
        return off[i] <= 0;
    }

    /** The side of the mold a column gets: what is beside the middle goes on for as long as the way is wider than the mold. */
    int of(int i) {
        int s = Math.abs(side[i]), kept = mold.half() < 2 ? 0 : 1;
        if (more == 0) return side[i];
        return s == 0 ? 0 : Integer.signum(side[i]) * Math.max(Math.min(s, kept), s - more);
    }

    private void posts(List<double[]> mid, double[] gone, double all) {
        for (int r = 0, k = 0; r <= all + 0.5; r++) {
            int slice = r % mold.length;
            double run = Math.min(r, all);
            while (k < gone.length - 2 && gone[k + 1] < run) k++;
            double[] a = mid.get(k), b = mid.get(k + 1);
            double l = gone[k + 1] - gone[k], t = l < 1e-9 ? 0 : (run - gone[k]) / l, ux = l < 1e-9 ? 0 : (b[0] - a[0]) / l, uz = l < 1e-9 ? 0 : (b[2] - a[2]) / l;
            for (int s = -half; s <= half; s++) {
                double x = Mth.lerp(t, a[0], b[0]) - uz * s, z = Mth.lerp(t, a[2], b[2]) + ux * s, near = Double.MAX_VALUE;
                int best = -1;
                for (int dx = -1; dx <= 1; dx++) // the closest one that is on that side
                    for (int dz = -1; dz <= 1; dz++) {
                        int cx = (int) Math.round(x) + dx - x0, cz = (int) Math.round(z) + dz - z0, i = cz * w + cx;
                        if (cx < 0 || cx >= w || i < 0 || i >= side.length || !in(i) || side[i] != s) continue;
                        double far = Mth.square(cx + x0 - x) + Mth.square(cz + z0 - z);
                        if (far >= near - NEAR) continue;
                        near = far;
                        best = i;
                    }
                if (best >= 0 && mold.alone(of(best), slice)) along[best] = slice;
            }
        }
    }

    private void rails() {
        int n = side.length;
        for (int i = 0; i < n - w; i++)
            for (int dx = -1; dx <= 1; dx += 2) {
                int x = i % w + dx, o = i + w + dx;
                if (x < 0 || x >= w || !rail(i) || !rail(o) || of(i) != of(o)) continue;
                int one = i + dx, other = i + w;
                if (rail(one) && of(one) == of(i) || rail(other) && of(other) == of(i)) continue;
                int c = Math.abs(side[one]) > Math.abs(side[other]) ? one : other; // the outer one: the way stays as wide as it is
                if (way[c] == null) continue;
                side[c] = side[i];
                along[c] = mold.calm(of(i));
                way[c] = way[i];
                off[c] = 0;
            }
    }

    /** On the inside of a bend a rail can come to stand beside itself, and closes a little pen. The pieces that lead nowhere are floor again. */
    private void pens(boolean[] end) {
        int[] by = {1, w, -1, -w};
        for (int pass = 0; pass < 4; pass++) {
            boolean some = false;
            for (int i = w + 1; i < side.length - w - 1; i++) {
                if (!rail(i)) continue;
                int rails = 0, floor = 0;
                boolean pen = false;
                for (int k = 0; k < 4; k++) {
                    int o = i + by[k], next = i + by[(k + 1) % 4];
                    if (like(i, o)) {
                        rails++;
                        pen |= like(i, next) && like(i, o + by[(k + 1) % 4]);
                    } else if (in(o) && Math.abs(side[o]) < Math.abs(side[i])) floor++;
                }
                if (!(pen && rails == 2 && floor > 0 || rails == 1 && floor > 1 && !end[i])) continue;
                side[i] -= Integer.signum(side[i]);
                some = true;
            }
            if (!some) return;
        }
    }

    private boolean like(int i, int o) {
        return rail(o) && of(o) == of(i);
    }

    /** Whether a piece of a rail is there. */
    boolean rail(int i) {
        return in(i) && mold.rail(of(i), along[i]);
    }
}
