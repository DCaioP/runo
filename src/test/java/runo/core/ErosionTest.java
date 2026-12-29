package runo.core;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class ErosionTest {
    private static final int W = 41;

    private static double[] hill() {
        var h = new double[W * W];
        for (int i = 0; i < h.length; i++) h[i] = 64 + Math.round(16 * Math.exp(-(Math.pow(i % W - 20, 2) + Math.pow(i / W - 20, 2)) / 90));
        return h;
    }

    private static double[] all(double v) {
        var a = new double[W * W];
        Arrays.fill(a, v);
        return a;
    }

    @Test
    void notOneBlockMoreOrLess() {
        for (int times = 1; times < 20; times += 3) assertEquals(0, Arrays.stream(Erosion.rain(hill(), all(1), all(1), W, W, 5, 9, times)).sum(), times + " times");
        assertEquals(0, Arrays.stream(Erosion.slide(hill(), all(1), all(1), W, W, 5)).sum());
    }

    @Test
    void itDigsAboveAndLeavesBelow() {
        var h = hill();
        var change = Erosion.rain(h, all(1), all(1), W, W, 5, 9, 14);
        double from = 0, to = 0;
        int dug = 0, left = 0;
        for (int i = 0; i < h.length; i++) {
            if (change[i] < 0) {
                from += h[i] * -change[i];
                dug -= change[i];
            } else {
                to += h[i] * change[i];
                left += change[i];
            }
        }
        assertTrue(dug > 30, "dug " + dug);
        assertTrue(from / dug > to / left + 1, "from " + from / dug + " to " + to / left);
    }

    @Test
    void flatLandStaysFlat() {
        // The ground has soft spots that lead the water, but where nothing is steep it takes little.
        int moved = Arrays.stream(Erosion.rain(all(70), all(1), all(1), W, W, 5, 9, 7)).map(Math::abs).sum();
        assertTrue(moved < W * W / 12, "moved " + moved);
    }

    @Test
    void whatHasToStayStays() {
        var gives = all(1);
        var h = hill();
        for (int i = 0; i < h.length; i++) if (i % W > 22) gives[i] = 0;
        h[20 * W + 5] = Double.NaN;
        var change = Erosion.rain(h, gives, all(1), W, W, 5, 9, 14);
        for (int i = 0; i < h.length; i++) if (gives[i] == 0 || Double.isNaN(h[i])) assertEquals(0, change[i]);
    }

    @Test
    void aWallLiesDown() {
        var h = new double[W * W];
        for (int i = 0; i < h.length; i++) h[i] = i % W < 20 ? 74 : 64;
        var change = Erosion.slide(h, all(1), all(1), W, W, 60);
        for (int i = 0; i < h.length; i++) h[i] += change[i];
        for (int i = 0; i < h.length; i++) if (i % W < W - 1) assertTrue(h[i] - h[i + 1] <= 2, "still " + h[i] + " beside " + h[i + 1]);
    }
}
