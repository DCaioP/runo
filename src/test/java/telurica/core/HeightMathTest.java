package telurica.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HeightMathTest {
    @Test
    void smoothingKeepsFlatLandFlat() {
        var flat = new double[81];
        java.util.Arrays.fill(flat, 7);
        for (double v : HeightMath.smooth(flat, 9, 9)) assertEquals(7, v, 1e-9);
    }

    @Test
    void smoothingLowersAPeakAndStaysInRange() {
        var h = new double[81];
        h[40] = 10;
        var s = HeightMath.smooth(h, 9, 9);
        assertTrue(s[40] < 10 && s[40] > 0);
        for (double v : s) assertTrue(v >= 0 && v <= 10);
        assertEquals(s[39], s[41], 1e-9, "the same on both sides");
    }

    @Test
    void smoothingLeavesHolesInTheMapAlone() {
        var h = new double[25];
        h[12] = Double.NaN;
        var s = HeightMath.smooth(h, 5, 5);
        assertTrue(Double.isNaN(s[12]));
        assertEquals(0, s[11], 1e-9);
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

    @Test
    void riverStartsAndEndsWhereItWasAsked() {
        assertEquals(0, HeightMath.meander(0, 60, 4, 9), 1e-6);
        assertEquals(0, HeightMath.meander(1, 60, 4, 9), 1e-6);
    }
}
