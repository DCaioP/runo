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
