package runo.core;

/** Height maps as plain numbers, so the shaping rules can be tested without a game running. */
public final class HeightMath {
    private HeightMath() {}

    /** How far apart the blocks are that each pass of the wind looks at, from a breeze to a gale. The wider it looks, the larger the hills it takes away. */
    private static final int[][] WIND = {{1}, {1}, {1, 2}, {1, 2, 3, 1}, {1, 2, 4, 5, 3, 1}};
    public static final int STRONGEST = WIND.length;

    /** The land after the wind, {@code strength} from 1 to {@link #STRONGEST}. */
    public static double[] blow(double[] h, int w, int d, int strength) {
        int k = Math.max(1, Math.min(STRONGEST, strength));
        var out = h;
        for (int step : WIND[k - 1]) out = smooth(out, w, d, step);
        if (k == 1) for (int i = 0; i < h.length; i++) out[i] = (out[i] + h[i]) / 2;
        return out;
    }

    /** One Gaussian pass (sigma about 1.2 blocks, times the step). Cells marked NaN are holes and are ignored. */
    public static double[] smooth(double[] h, int w, int d, int step) {
        var out = new double[h.length];
        for (int z = 0; z < d; z++)
            for (int x = 0; x < w; x++) {
                int i = z * w + x;
                if (Double.isNaN(h[i])) {
                    out[i] = Double.NaN;
                    continue;
                }
                double sum = 0, weight = 0;
                for (int dz = -2; dz <= 2; dz++)
                    for (int dx = -2; dx <= 2; dx++) {
                        int nx = x + dx * step, nz = z + dz * step;
                        if (nx < 0 || nz < 0 || nx >= w || nz >= d || Double.isNaN(h[nz * w + nx])) continue;
                        double k = NEAR[dx * dx + dz * dz];
                        sum += k * h[nz * w + nx];
                        weight += k;
                    }
                out[i] = sum / weight;
            }
        return out;
    }

    private static final double[] NEAR = new double[9];

    static {
        for (int i = 0; i < NEAR.length; i++) NEAR[i] = Math.exp(-i / 3.0);
    }

    /** How solid each cell of a cube is once it is blurred along its three axes, 0 to 1. A flat wall is over half on one side and under it on the other, at any slope. */
    public static double[] soften(boolean[] solid, int side) {
        var in = new double[solid.length];
        for (int i = 0; i < in.length; i++) in[i] = solid[i] ? 1 : 0;
        for (int step = 1; step < in.length; step *= side) {
            var out = new double[in.length];
            for (int i = 0; i < in.length; i++) {
                int at = i / step % side, first = i - at * step;
                for (int d = -2; d <= 2; d++) out[i] += in[first + Math.max(0, Math.min(side - 1, at + d)) * step] * BELL[d + 2];
            }
            in = out;
        }
        return in;
    }

    private static final double[] BELL = {1 / 16.0, 4 / 16.0, 6 / 16.0, 4 / 16.0, 1 / 16.0};

    /** 1 in the middle of a brush, easing to 0 at the edge. */
    public static double falloff(double distance, double radius) {
        double t = Math.max(0, Math.min(1, 1 - distance / (radius + 1)));
        return t * t * (3 - 2 * t);
    }

    /** Fraction of the way from a to b, on the ground plane, of the point closest to p. */
    public static double along(double ax, double az, double bx, double bz, double px, double pz) {
        double dx = bx - ax, dz = bz - az, len = dx * dx + dz * dz;
        return len == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len));
    }

    private static double lattice(int x, int z, long seed) {
        long n = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        n = (n ^ n >>> 30) * 0xBF58476D1CE4E5B9L;
        n = (n ^ n >>> 27) * 0x94D049BB133111EBL;
        return ((n ^ n >>> 31) >>> 11) * 0x1.0p-53;
    }

    /** Smooth value noise in 0..1. */
    public static double noise(double x, double z, long seed) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = lattice(ix, iz, seed), b = lattice(ix + 1, iz, seed), c = lattice(ix, iz + 1, seed), e = lattice(ix + 1, iz + 1, seed);
        return (a + (b - a) * fx) * (1 - fz) + (c + (e - c) * fx) * fz;
    }

    /** Sharp crests and carved valleys, 0..1: what makes a raised hill look weathered. */
    public static double ridges(double x, double z, long seed) {
        double sum = 0, amp = 0.55, total = 0;
        for (int o = 0; o < 4; o++) {
            double n = 1 - Math.abs(noise(x, z, seed + o * 7919L) * 2 - 1);
            sum += amp * n * n;
            total += amp;
            x = x * 2.03 + 17.3;
            z = z * 2.03 - 9.1;
            amp *= 0.5;
        }
        return sum / total;
    }

    /** Height added by a mountain at a distance from its centre, before rounding. */
    public static double mountain(double dx, double dz, double radius, double height, long seed) {
        double r = Math.sqrt(dx * dx + dz * dz) / (radius + 0.5);
        // The outline only bites inwards, so the foot never leaves the brush as a cliff.
        r += noise(dx / 9.0, dz / 9.0, seed + 31) * 0.32 * Math.min(1, r * r * 3);
        if (r >= 1) return 0;
        // A rounded back with a hint of a peak: a bare cone would end in a needle one block wide.
        double bell = 1 - r * r, body = 0.68 * bell * bell + 0.32 * (1 - r);
        double rock = ridges(dx / (radius * 0.55 + 4), dz / (radius * 0.55 + 4), seed);
        double near = Math.min(1, r / 0.55);
        rock = Math.max(rock, 1 - near * near * (3 - 2 * near)); // the summit is where it was asked, as high as it was asked
        return Math.max(0, height * body * (0.55 + 0.45 * Math.min(1, rock)));
    }

    /** Sideways wander of a river, in blocks, at a fraction of its length. */
    public static double meander(double t, double length, double width, long seed) {
        double swing = Math.min(length * 0.12, width * 1.6);
        double ends = Math.sin(Math.PI * t);
        return ends * swing * (Math.sin(t * length / (width * 3 + 6) * Math.PI + (seed & 7)) * 0.7 + (noise(t * length / 14, 0, seed) - 0.5) * 0.8);
    }
}
