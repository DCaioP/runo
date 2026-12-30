package runo.core;

import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.util.Arrays;

/**
 * The cheapest wall between one part of a grid and another. Every place has a price for being walled up; what goes from place to place goes to the four beside it,
 * so a wall may run on from corner to corner. As much as can run through is sent through, and where it can take no more is where the wall belongs.
 */
final class Cut {
    /** The price of a place where no wall can stand. */
    static final int OPEN = 1 << 24;
    private final int wide, n;
    private final int[] price, used, along;
    private final boolean[] out;
    /** Each place is two: where one comes in, and where one goes on; between them is the price. */
    private final int[] rank, queue, way;
    private final byte[] next;
    private final IntArrayList from = new IntArrayList();
    private int total;

    /**
     * @param price what a wall costs in each place, 0 where nothing gets through as it is
     * @param out   the places that have to be kept away from
     */
    Cut(int wide, int[] price, boolean[] out) {
        this.wide = wide;
        this.price = price;
        this.out = out;
        n = price.length;
        used = new int[n];
        along = new int[n * 4];
        rank = new int[n * 2];
        queue = new int[n * 2];
        way = new int[n * 2 + 1];
        next = new byte[n * 2];
    }

    /** That place belongs inside, from now on. */
    void from(int i) {
        price[i] = OPEN;
        from.add(i);
    }

    /**
     * Whether a wall that costs no more than that keeps them apart: 1 or 0, or -1 when it is not known yet at that time. It goes on from where it was, also when
     * more places came inside since.
     */
    int close(int most, long until) {
        while (total <= most) {
            if (System.nanoTime() > until) return -1;
            if (!spread()) return 1;
            Arrays.fill(next, (byte) 0);
            for (int k = 0; k < from.size() && total <= most; k++)
                for (int more; total <= most && (more = push(2 * from.getInt(k) + 1, most + 1 - total)) > 0; ) total += more;
        }
        return 0;
    }

    /** Where it stands: of all that cost the same, the one closest to the inside. */
    IntArrayList wall() {
        var all = new IntArrayList();
        for (int i = 0; i < n; i++) if (rank[2 * i] >= 0 && rank[2 * i + 1] < 0 && price[i] > 0 && !out[i]) all.add(i);
        return all;
    }

    private int beside(int i, int way) {
        return switch (way) {
            case 0 -> i % wide == 0 ? -1 : i - 1;
            case 1 -> i % wide == wide - 1 ? -1 : i + 1;
            case 2 -> i - wide;
            default -> i + wide < n ? i + wide : -1;
        };
    }

    /** Where the arc number {@code k} of that node goes, or -1. */
    private int target(int node, int k) {
        int i = node >> 1;
        if (k == 0) return node ^ 1;
        int j = beside(i, k - 1);
        if (j < 0) return -1;
        return (node & 1) == 1 ? price[j] == 0 ? -1 : 2 * j : 2 * j + 1;
    }

    /** How much more can go that way. */
    private int room(int node, int k) {
        int i = node >> 1;
        if (k == 0) return (node & 1) == 0 ? price[i] - used[i] : used[i];
        return (node & 1) == 1 ? OPEN : along[beside(i, k - 1) * 4 + (k - 1 ^ 1)]; // back where it came from
    }

    private void send(int node, int k, int much) {
        int i = node >> 1;
        if (k == 0) used[i] += (node & 1) == 0 ? much : -much;
        else if ((node & 1) == 1) along[i * 4 + k - 1] += much;
        else along[beside(i, k - 1) * 4 + (k - 1 ^ 1)] -= much;
    }

    /** How many steps every place is from the inside, through what has room left. False when there is no way out any more. */
    private boolean spread() {
        Arrays.fill(rank, -1);
        int head = 0, tail = 0, end = Integer.MAX_VALUE;
        for (int k = 0; k < from.size(); k++) {
            int node = 2 * from.getInt(k) + 1;
            rank[node] = 0;
            queue[tail++] = node;
        }
        while (head < tail) {
            int node = queue[head++];
            if (rank[node] >= end) break;
            for (int k = 0; k < 5; k++) {
                int to = target(node, k);
                if (to < 0 || rank[to] >= 0 || room(node, k) <= 0) continue;
                rank[to] = rank[node] + 1;
                if ((to & 1) == 0 && out[to >> 1]) end = rank[to];
                else queue[tail++] = to;
            }
        }
        return end < Integer.MAX_VALUE;
    }

    /** One way out from there, with as much as fits through it. */
    private int push(int start, int most) {
        int at = start, steps = 0;
        while (true) {
            if ((at & 1) == 0 && out[at >> 1]) {
                int much = most;
                for (int i = 0; i < steps; i++) much = Math.min(much, room(way[i], next[way[i]]));
                for (int i = 0; i < steps; i++) send(way[i], next[way[i]], much);
                return much;
            }
            boolean on = false;
            for (; next[at] < 5; next[at]++) {
                int to = target(at, next[at]);
                if (to < 0 || rank[to] != rank[at] + 1 || room(at, next[at]) <= 0) continue;
                way[steps++] = at;
                at = to;
                on = true;
                break;
            }
            if (on) continue;
            if (steps == 0) return 0;
            at = way[--steps];
            next[at]++;
        }
    }
}
