package runo.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CurveTest {
    private static final List<double[]> BENDS = List.of(new double[]{0, 0}, new double[]{20, 0}, new double[]{24, 18}, new double[]{60, 20}, new double[]{58, -9});

    @Test
    void itGoesThroughEveryPoint() {
        var line = Curve.through(BENDS);
        for (var p : BENDS) assertTrue(line.stream().anyMatch(q -> Curve.far(p, q) < 1e-6), "misses " + p[0] + "," + p[1]);
        for (int i = 1; i < line.size(); i++) assertTrue(Curve.far(line.get(i - 1), line.get(i)) < 1.01, "a gap of " + Curve.far(line.get(i - 1), line.get(i)));
    }

    @Test
    void itHasNoCornersAndDoesNotSwingWide() {
        var line = Curve.through(BENDS);
        for (int i = 2; i < line.size(); i++) {
            var a = line.get(i - 2);
            var b = line.get(i - 1);
            var c = line.get(i);
            double turn = Math.abs(Math.IEEEremainder(Math.atan2(c[1] - b[1], c[0] - b[0]) - Math.atan2(b[1] - a[1], b[0] - a[0]), 2 * Math.PI));
            assertTrue(turn < Math.toRadians(35), "a corner of " + Math.toDegrees(turn) + " at " + b[0] + "," + b[1]);
        }
        assertTrue(Curve.length(line) < 1.25 * (20 + 18.5 + 36 + 29), "too long: " + Curve.length(line));
    }

    /** The sharpest turn over two blocks to each side, in degrees. By blocks and not by points: a line may have them closer together than another. */
    private static double sharpest(List<double[]> line) {
        double most = 0;
        for (int i = 0; i < line.size(); i++) {
            int from = i, to = i;
            while (from > 0 && Curve.far(line.get(from), line.get(i)) < 2) from--;
            while (to < line.size() - 1 && Curve.far(line.get(to), line.get(i)) < 2) to++;
            double[] a = line.get(from), b = line.get(i), c = line.get(to);
            if (Curve.far(a, b) < 2 || Curve.far(b, c) < 2) continue; // too near an end
            most = Math.max(most, Math.abs(Math.toDegrees(Math.IEEEremainder(Math.atan2(c[1] - b[1], c[0] - b[0]) - Math.atan2(b[1] - a[1], b[0] - a[0]), 2 * Math.PI))));
        }
        return most;
    }

    @Test
    void whatIsWalkedKeepsToThePostsWithoutTheirCorners() {
        var line = Curve.walked(BENDS);
        var ends = new double[][]{line.get(0), line.get(line.size() - 1)};
        assertArrayEquals(BENDS.get(0), ends[0], 1e-6, "it begins where it was begun");
        assertArrayEquals(BENDS.get(BENDS.size() - 1), ends[1], 1e-6, "and ends where it was ended");
        for (var p : BENDS) assertTrue(line.stream().anyMatch(q -> Curve.far(p, q) < 1.2), "too far from " + p[0] + "," + p[1]);
        assertTrue(sharpest(line) < sharpest(Curve.through(BENDS)), sharpest(line) + " and it was " + sharpest(Curve.through(BENDS)));
        for (int i = 1; i < line.size(); i++) assertTrue(Curve.far(line.get(i - 1), line.get(i)) < 0.8, "a gap");
    }

    @Test
    void aHandThatTremblesDrawsASteadyWay() {
        for (int seed = 1; seed <= 20; seed++) {
            var r = new java.util.Random(seed);
            var hand = new java.util.ArrayList<double[]>();
            for (int x = 0; x <= 60; x++) hand.add(new double[]{x, Math.round(8 * Math.sin(x * 0.1) + 0.7 * r.nextGaussian())});
            var line = Curve.soft(hand, 4, 2.5);
            for (var p : line) if (p[0] > 4 && p[0] < 56) assertEquals(8 * Math.sin(p[0] * 0.1), p[1], 2, seed + ": it is still the way that was meant, at " + p[0]); // its ends stay where the hand began and let go
            assertTrue(sharpest(line) < 40 && sharpest(line) < 0.6 * sharpest(hand), seed + ": a corner of " + sharpest(line) + ", and the hand had " + sharpest(hand));
        }
    }

    @Test
    void aBridgeHasNoLonelyStepInItsMiddle() {
        for (int rise : new int[]{1, -1, 2}) for (double x = 10; x <= 30; x++) assertEquals(10 + Math.max(0, rise), Curve.floor(10, 10 + rise, x, 40), 1e-9, "level at " + x);
        assertEquals(10, Curve.floor(10, 11, 0, 40), 1e-9);
        assertEquals(11, Curve.floor(10, 11, 40, 40), 1e-9);
        assertEquals(13, Curve.floor(10, 16, 20, 40), 1e-9, "a long slope is even");
    }

    @Test
    void oneOrTwoPointsAreFineToo() {
        assertEquals(1, Curve.through(List.of(new double[]{3, 3}, new double[]{3, 3})).size());
        for (var p : Curve.through(List.of(new double[]{0, 0}, new double[]{10, 5}))) assertEquals(p[0] / 2, p[1], 1e-6, "straight");
    }

    @Test
    void theWayNeverClimbsTooFast() {
        var line = Curve.through(BENDS);
        var land = new double[line.size()];
        for (int i = 0; i < land.length; i++) land[i] = i < land.length / 3 ? 4 : i < land.length / 2 ? 24 : 9 + i % 3;
        var h = Curve.grade(line, land, 0.5);
        for (int i = 1; i < h.length; i++) assertTrue(Math.abs(h[i] - h[i - 1]) <= 0.5 * Curve.far(line.get(i - 1), line.get(i)) + 1e-6, "at " + i);
        var flat = new double[line.size()];
        java.util.Arrays.fill(flat, 7);
        assertArrayEquals(flat, Curve.grade(line, flat, 0.5), 1e-9);
        var bumps = flat.clone();
        for (int i = 10; i < bumps.length - 10; i += 9) bumps[i] = 8;
        for (double v : Curve.grade(line, bumps, 0.5)) assertEquals(7, Math.round(v), "a bump is not followed");
    }
}
