package runo.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HeightMathTest {
    @Test
    void smoothingKeepsFlatLandFlat() {
        var flat = new double[81];
        java.util.Arrays.fill(flat, 7);
        for (double v : HeightMath.smooth(flat, 9, 9, 1)) assertEquals(7, v, 1e-9);
    }

    @Test
    void smoothingLowersAPeakAndStaysInRange() {
        var h = new double[81];
        h[40] = 10;
        var s = HeightMath.smooth(h, 9, 9, 1);
        assertTrue(s[40] < 10 && s[40] > 0);
        for (double v : s) assertTrue(v >= 0 && v <= 10);
        assertEquals(s[39], s[41], 1e-9, "the same on both sides");
    }

    @Test
    void smoothingLeavesHolesInTheMapAlone() {
        var h = new double[25];
        h[12] = Double.NaN;
        var s = HeightMath.smooth(h, 5, 5, 1);
        assertTrue(Double.isNaN(s[12]));
        assertEquals(0, s[11], 1e-9);
    }

    @Test
    void aStrongerWindLeavesLessOfAHill() {
        int side = 41;
        var h = new double[side * side];
        for (int i = 0; i < h.length; i++) h[i] = 8 * Math.exp(-(Math.pow(i % side - 20, 2) + Math.pow(i / side - 20, 2)) / 40.0) + (i * 7 % 3 == 0 ? 1 : 0);
        double before = relief(h), last = before;
        for (int k = 1; k <= HeightMath.STRONGEST; k++) {
            double now = relief(HeightMath.blow(h, side, side, k));
            assertTrue(now < last, "strength " + k + ": " + now + " after " + last);
            last = now;
        }
        assertTrue(last < before / 3, "at full strength: " + last + " of " + before);
        assertArrayEquals(HeightMath.smooth(h, side, side, 1), HeightMath.blow(h, side, side, 2), 1e-12, "two is how it was before there was a choice");
        for (double v : HeightMath.blow(h, side, side, 5)) assertTrue(v >= 0 && v <= 9);
    }

    private static double relief(double[] h) {
        return java.util.Arrays.stream(h).max().orElseThrow() - java.util.Arrays.stream(h).min().orElseThrow();
    }

    @Test
    void brushFadesFromCentreToEdge() {
        assertEquals(1, HeightMath.falloff(0, 8), 1e-9);
        assertTrue(HeightMath.falloff(4, 8) > HeightMath.falloff(7, 8));
        assertEquals(0, HeightMath.falloff(20, 8), 1e-9);
    }

    @Test
    void alongIsZeroAtOneEndAndOneAtTheOther() {
        assertEquals(0, HeightMath.along(0, 0, 10, 0, -5, 3), 1e-9);
        assertEquals(1, HeightMath.along(0, 0, 10, 0, 15, 3), 1e-9);
        assertEquals(0.5, HeightMath.along(0, 0, 10, 0, 5, -8), 1e-9);
        assertEquals(0, HeightMath.along(4, 4, 4, 4, 9, 9), 1e-9, "a line without length");
    }

    @Test
    void noiseIsTheSameEveryTimeAndBetweenZeroAndOne() {
        for (int i = 0; i < 500; i++) {
            double n = HeightMath.noise(i * 0.37, i * -1.13, 42);
            assertTrue(n >= 0 && n <= 1);
            assertEquals(n, HeightMath.noise(i * 0.37, i * -1.13, 42));
        }
    }

    private static boolean[] shape(int side, java.util.function.Predicate<int[]> solid) {
        var out = new boolean[side * side * side];
        for (int i = 0; i < out.length; i++) out[i] = solid.test(new int[]{i % side, i / side % side, i / (side * side)});
        return out;
    }

    @Test
    void polishingLeavesAFlatWallAlone() {
        int side = 11;
        for (var plane : new int[][]{{1, 0, 0}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}}) {
            int at = 5 * (plane[0] + plane[1] + plane[2]);
            var wall = shape(side, p -> p[0] * plane[0] + p[1] * plane[1] + p[2] * plane[2] <= at);
            var soft = HeightMath.soften(wall, side);
            for (int i = 0; i < wall.length; i++) {
                int x = i % side, z = i / side % side, y = i / (side * side);
                if (x < 2 || y < 2 || z < 2 || x > side - 3 || y > side - 3 || z > side - 3) continue;
                assertEquals(wall[i], soft[i] > 0.5, "at " + x + " " + z + " " + y + ": " + soft[i]);
            }
        }
    }

    @Test
    void polishingWearsCornersAndFillsHollows() {
        int side = 11, mid = 5;
        var corner = HeightMath.soften(shape(side, p -> p[0] <= mid && p[1] <= mid && p[2] <= mid), side);
        assertTrue(corner[mid + mid * side + mid * side * side] < 0.5, "a corner goes");
        assertTrue(corner[mid + 2 * side + 2 * side * side] > 0.5, "the middle of a side stays");
        var hollow = HeightMath.soften(shape(side, p -> p[2] <= mid && !(p[0] == mid && p[1] == mid && p[2] == mid)), side);
        assertTrue(hollow[mid + mid * side + mid * side * side] > 0.5, "a hole of one block is filled");
        for (double d : HeightMath.soften(new boolean[27], 3)) assertEquals(0, d, 1e-9);
    }

    @Test
    void mountainReachesItsHeightAndEndsAtItsFoot() {
        double top = 0;
        for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) {
            double h = HeightMath.mountain(x, z, 20, 24, 5);
            assertTrue(h >= 0 && h <= 24.5, "height " + h);
            if (Math.hypot(x, z) > 21) assertEquals(0, h, 1e-9);
            top = Math.max(top, h);
        }
        assertTrue(top > 24 * 0.75, "summit " + top);
    }

    @Test
    void mountainDoesNotEndInANeedle() {
        for (long seed = 0; seed < 20; seed++) for (int radius : new int[]{12, 20, 40}) {
            double beside = Math.min(HeightMath.mountain(2, 0, radius, 20, seed), HeightMath.mountain(0, -2, radius, 20, seed));
            assertTrue(beside > 20 * 0.7, radius + " " + seed + ": " + beside);
        }
    }

    /** As high as asked where it was asked, and nothing outside the brush: no foot that ends as a wall. */
    @Test
    void theNoiseOfAVolumeHasNoSteps() {
        double low = 1, high = 0;
        for (int i = 0; i < 4000; i++) {
            double x = i * 0.037, y = i * 0.071 - 90, z = i * -0.053;
            double n = HeightMath.noise(x, y, z, 7);
            low = Math.min(low, n);
            high = Math.max(high, n);
            assertTrue(Math.abs(n - HeightMath.noise(x, y + 0.01, z, 7)) < 0.05, "a step at " + y);
        }
        assertTrue(low >= 0 && high <= 1 && high - low > 0.6, low + " to " + high);
    }

    @Test
    void everyMountainStandsWhereItWasAsked() {
        for (long seed = 0; seed < 20; seed++) for (int radius : new int[]{6, 12, 20, 40}) {
            assertEquals(16, HeightMath.range(0, 0, radius, radius * 0.45, 16, seed), 0.01);
            assertEquals(16, HeightMath.mesa(0, 0, radius, 16, seed), 0.01);
            assertEquals(16, HeightMath.dune(0, 0, radius, 16), 0.01);
            assertTrue(HeightMath.crater(0, 0, radius, 16, seed) < -5);
            double rim = 0;
            for (int i = 0; i < 360; i++) {
                double u = Math.cos(Math.toRadians(i)), w = Math.sin(Math.toRadians(i)), r = radius + 0.5;
                for (double h : new double[]{HeightMath.range(u * r, w * r, radius, radius * 0.45, 16, seed), HeightMath.mesa(u * r, w * r, radius, 16, seed), HeightMath.dune(u * r, w * r, radius, 16), HeightMath.crater(u * r, w * r, radius, 16, seed)})
                    assertTrue(Math.abs(h) < 2, "the edge at " + i + " of " + radius + ": " + h);
                rim = Math.max(rim, HeightMath.crater(u * r * 0.56, w * r * 0.56, radius, 16, seed));
            }
            assertTrue(rim > 10 && rim <= 16.01, "the rim: " + rim);
        }
    }

    @Test
    void riverStartsAndEndsWhereItWasAsked() {
        assertEquals(0, HeightMath.meander(0, 60, 4, 9), 1e-6);
        assertEquals(0, HeightMath.meander(1, 60, 4, 9), 1e-6);
    }
}
