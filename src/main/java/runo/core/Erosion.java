package runo.core;

/** What water does to a land: it takes earth from where it runs and leaves it where it rests. Plain numbers, and never one block more or less than there was. */
public final class Erosion {
    /** How much water can carry, how much of that it takes at once, how fast it lets go of what is too much, and the most it digs in one place. */
    private static final double CARRY = 0.6, TAKE = 0.6, DROP = 0.25, MOST = 1.2;
    /** Less water than that only wets the ground. */
    private static final double LITTLE = 3;
    /** Steeper than that, in blocks, earth does not stay. */
    private static final int REST = 2;
    private static final double DIAGONAL = Math.sqrt(2);
    private static final int[][] AROUND = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

    private Erosion() {}

    /**
     * Rain. {@code h} is the height of each column, NaN where there is none; {@code gives} from 0 to 1 how easily it is worn, 0 for what has to stay as it is and takes nothing either; {@code wet}
     * from 0 to 1 how much of the water there is at each place: it falls where that is 1, and has dried out where it is 0. {@code x0} and {@code z0} say where in the world
     * that is, for the ground has soft spots, and they stay where they are. Answers by how many blocks each column changes.
     */
    public static int[] rain(double[] h, double[] gives, double[] wet, int w, int d, int x0, int z0, int times) {
        gives = gives.clone();
        for (int i = 0; i < h.length; i++) if (Double.isNaN(h[i])) gives[i] = 0;
        double[] now = h.clone(), change = new double[h.length], hollows = new double[h.length]; // small ones, always in the same places, by which the water finds its way
        for (int i = 0; i < hollows.length; i++) hollows[i] = 3 * HeightMath.noise((x0 + i % w) * 0.14, (z0 + i / w) * 0.14, 83) + 0.7 * HeightMath.noise((x0 + i % w) * 0.37, (z0 + i / w) * 0.37, 89);
        for (int n = 0; n < times; n++) {
            var step = flow(now, gives, wet, hollows, w, d);
            for (int pass = 0; pass < 4; pass++) settle(now, step, gives, wet, w, d);
            for (int i = 0; i < h.length; i++) {
                change[i] += step[i];
                now[i] += step[i];
            }
        }
        return whole(change, gives);
    }

    /** From the highest place to the lowest, each gives its water and what is in it to the lowest one beside it. So streams meet, and the more water there is the deeper it digs. */
    private static double[] flow(double[] h, double[] gives, double[] wet, double[] hollows, int w, int d) {
        // Land made of blocks is all steps, and water would stand on each of them: it runs over the slope they stand for.
        var land = HeightMath.smooth(HeightMath.smooth(h, w, d, 1), w, d, 2);
        var g = land.clone();
        for (int i = 0; i < g.length; i++) g[i] += hollows[i];
        var order = new long[g.length];
        for (int i = 0; i < g.length; i++) order[i] = Double.isNaN(g[i]) ? Long.MAX_VALUE : (long) ((4096 - g[i]) * 65536) << 24 | i;
        java.util.Arrays.sort(order);
        double[] water = new double[g.length], load = new double[g.length], change = new double[g.length];
        for (long o : order) {
            if (o == Long.MAX_VALUE) break;
            int i = (int) (o & 0xFFFFFF);
            if (wet[i] >= 1) water[i]++;
            int x = i % w, z = i / w, to = -1;
            double steep = 0, far = 1;
            for (int k = Math.max(0, z - 1); k <= Math.min(d - 1, z + 1); k++)
                for (int j = Math.max(0, x - 1); j <= Math.min(w - 1, x + 1); j++) {
                    int n = k * w + j;
                    if (n == i || Double.isNaN(g[n])) continue;
                    double away = j == x || k == z ? 1 : DIAGONAL, s = (g[i] - g[n]) / away;
                    if (s > steep) {
                        steep = s;
                        to = n;
                        far = away;
                    }
                }
            steep = to < 0 ? 0 : Math.max(0, (land[i] - land[to]) / far); // on level ground it only stands
            double room = to < 0 ? 0 : CARRY * Math.sqrt(Math.max(0, water[i] - LITTLE)) * Math.min(steep, 2) * wet[i], left;
            if (load[i] > room) left = to < 0 ? load[i] : (load[i] - room) * DROP;
            else left = -Math.min((room - load[i]) * TAKE, Math.min(steep, MOST)) * gives[i];
            if (gives[i] <= 0) left = 0;
            change[i] += left;
            load[i] -= left;
            if (to < 0) continue;
            water[to] += water[i] * 0.98;
            load[to] += load[i];
        }
        return spread(change, gives, w, d);
    }

    /** What it leaves does not stand in heaps: it goes on to the lowest place beside it, less and less where the water dries out, or it would all stop along one line. */
    private static void settle(double[] h, double[] step, double[] gives, double[] wet, int w, int d) {
        for (int i = 0; i < h.length; i++) {
            if (step[i] <= 0) continue;
            int x = i % w, z = i / w, to = -1;
            for (int[] s : AROUND) {
                int nx = x + s[0], nz = z + s[1], n = nz * w + nx;
                if (nx < 0 || nz < 0 || nx >= w || nz >= d || gives[n] <= 0) continue;
                if (to < 0 || h[n] + step[n] < h[to] + step[to]) to = n;
            }
            if (to < 0) continue;
            double over = h[i] + step[i] - h[to] - step[to] - 0.8 - 4 * (1 - wet[to]);
            if (over <= 0) continue;
            double q = Math.min(step[i], over / 2);
            step[i] -= q;
            step[to] += q;
        }
    }

    /** A stream is wider than one block, and so is what it leaves: each column shares with those around it, and none of it is lost. */
    private static double[] spread(double[] change, double[] gives, int w, int d) {
        var out = new double[change.length];
        for (int i = 0; i < change.length; i++) {
            if (change[i] == 0) continue;
            int x = i % w, z = i / w;
            int far = change[i] < 0 ? 1 : 2; // it digs narrow, and leaves wide
            double sum = 0;
            for (int pass = 0; pass < 2; pass++)
                for (int k = Math.max(0, z - far); k <= Math.min(d - 1, z + far); k++)
                    for (int j = Math.max(0, x - far); j <= Math.min(w - 1, x + far); j++) {
                        if (gives[k * w + j] <= 0) continue;
                        double near = 1 / (1.0 + (far == 1 ? 1.5 : 0.4) * ((j - x) * (j - x) + (k - z) * (k - z)));
                        if (pass == 0) sum += near;
                        else out[k * w + j] += change[i] * near / sum;
                    }
        }
        return out;
    }

    /** Whole blocks, and as many put as taken: what is left over goes to the columns that were nearest to one more. */
    static int[] whole(double[] change, double[] gives) {
        var out = new int[change.length];
        var order = new java.util.ArrayList<Integer>();
        int sum = 0;
        for (int i = 0; i < out.length; i++) {
            if (gives[i] <= 0 || Math.abs(change[i]) < 1e-9) continue;
            sum += out[i] = (int) Math.floor(change[i]);
            order.add(i);
        }
        order.sort(java.util.Comparator.comparingDouble(i -> Math.floor(change[i]) - change[i]));
        for (int i = 0; sum < 0 && i < order.size(); i++, sum++) out[order.get(i)]++;
        return out;
    }

    /** A landslide: whatever stands more than two blocks above the ground beside it comes down, one block at a time, until it lies at a slope. */
    public static int[] slide(double[] h, double[] gives, double[] wet, int w, int d, int passes) {
        var now = h.clone();
        for (int p = 0; p < passes; p++) {
            var before = now.clone();
            boolean any = false;
            for (int i = 0; i < now.length; i++) {
                if (Double.isNaN(before[i]) || gives[i] <= 0 || wet[i] < 1) continue;
                int x = i % w, z = i / w, to = -1;
                for (int[] s : AROUND) {
                    int nx = x + s[0], nz = z + s[1], n = nz * w + nx;
                    if (nx < 0 || nz < 0 || nx >= w || nz >= d || Double.isNaN(now[n]) || gives[n] <= 0 || wet[n] <= 0) continue;
                    if (to < 0 || now[n] < now[to]) to = n;
                }
                if (to < 0 || now[i] - now[to] <= REST) continue;
                now[i]--;
                now[to]++;
                any = true;
            }
            if (!any) break;
        }
        var out = new int[h.length];
        for (int i = 0; i < out.length; i++) if (!Double.isNaN(h[i])) out[i] = (int) Math.round(now[i] - h[i]);
        return out;
    }
}
