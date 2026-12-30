package runo.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** From one line to another: both are there, nothing gets through, nothing hangs loose, and it is no thicker than it was said to be. */
class LoftTest {
    private static final Line CURVES = Line.PLAIN, CORNERS = new Line(Line.STRAIGHT, 0), LOOP = new Line(Line.LOOP, 0), BOX = new Line(Line.LOOP | Line.STRAIGHT, 0);

    private record Cell(int x, int y, int z) {}

    private static double[] p(double x, double y, double z) {
        return new double[]{x, z, y};
    }

    /** Each block, and how far it is from the first line. */
    private static Map<Cell, Double> cells(List<double[]> a, List<double[]> b, int bend, int thick, Line how) {
        var all = new LinkedHashMap<Cell, Double>();
        Loft.each(a, b, bend, thick, how, (x, y, z, part) -> {
            assertTrue(part > -1e-6 && part < 1 + 1e-6, "part " + part);
            assertTrue(all.put(new Cell(x, y, z), part) == null, "told of twice");
        });
        return all;
    }

    private static int pieces(Set<Cell> cells) {
        var left = new HashSet<>(cells);
        int n = 0;
        while (!left.isEmpty()) {
            n++;
            var next = new ArrayDeque<Cell>();
            next.add(left.iterator().next());
            left.remove(next.peek());
            while (!next.isEmpty()) {
                var c = next.poll();
                for (int i = 0; i < 27; i++) {
                    var q = new Cell(c.x + i % 3 - 1, c.y + i / 3 % 3 - 1, c.z + i / 9 - 1);
                    if (left.remove(q)) next.add(q);
                }
            }
        }
        return n;
    }

    /** Whether, from inside of what goes all around, there is no way out but at its two ends. */
    private static boolean tight(Set<Cell> wall, int high) {
        var seen = new HashSet<Cell>();
        var next = new ArrayDeque<Cell>();
        next.add(new Cell(0, 1, 0));
        while (!next.isEmpty()) {
            var c = next.poll();
            if (c.y <= 0 || c.y >= high || wall.contains(c) || !seen.add(c)) continue;
            if (Math.abs(c.x) > 60 || Math.abs(c.z) > 60) return false;
            for (int i = 0; i < 6; i++) next.add(new Cell(c.x + (i == 0 ? 1 : i == 1 ? -1 : 0), c.y + (i == 2 ? 1 : i == 3 ? -1 : 0), c.z + (i == 4 ? 1 : i == 5 ? -1 : 0)));
        }
        return true;
    }

    @Test
    void theSideOfARoofIsOneBlockInEachColumn() {
        for (int high : new int[]{0, 3, 6}) {
            var all = cells(List.of(p(0, 0, 0), p(12, 0, 0)), List.of(p(0, high, 6), p(12, high, 6)), 0, 1, CURVES);
            assertEquals(13 * 7, all.size(), "high " + high);
            for (int x = 0; x <= 12; x++) {
                assertEquals(0, all.get(new Cell(x, 0, 0)), 1e-6);
                assertEquals(1, all.get(new Cell(x, high, 6)), 1e-6);
            }
        }
    }

    /** Four corners below and a short ridge above: four sides, each going straight up to it. */
    @Test
    void aRoofFoldsAtItsCorners() {
        var all = cells(List.of(p(0, 0, 0), p(14, 0, 0), p(14, 0, 8), p(0, 0, 8)), List.of(p(4, 4, 4), p(10, 4, 4)), 0, 1, BOX);
        assertEquals(15 * 9, all.size());
        for (int x = 0; x <= 14; x++) for (int z = 0; z <= 8; z++) assertTrue(all.containsKey(new Cell(x, Math.min(Math.min(x, 14 - x), Math.min(z, 8 - z)), z)), "at " + x + ", " + z);
    }

    /** Both lines are in it, whatever they are like, and which end the second one was begun at makes no difference. */
    @Test
    void bothLinesAreThere() {
        var a = List.of(p(0, 0, 0), p(9, 3, 2), p(20, 0, 0));
        var b = List.of(p(2, 8, 12), p(12, 9, 15), p(18, 4, 12), p(22, 6, 9));
        for (var how : List.of(CURVES, CORNERS)) for (int bend : new int[]{0, 4, -3}) {
            var all = cells(a, b, bend, 1, how);
            for (var q : a) assertEquals(0, all.get(new Cell((int) q[0], (int) q[2], (int) q[1])), 1e-6);
            for (var q : b) assertEquals(1, all.get(new Cell((int) q[0], (int) q[2], (int) q[1])), 1e-6);
            var back = new ArrayList<>(b);
            java.util.Collections.reverse(back);
            assertEquals(all.keySet(), cells(a, back, bend, 1, how).keySet());
            assertEquals(1, pieces(all.keySet()));
        }
    }

    /** Bent up its middle is higher by that much, and lower the other way; its edges stay. */
    @Test
    void itSwells() {
        for (int bend : new int[]{3, -3}) {
            var all = cells(List.of(p(0, 10, 0), p(12, 10, 0)), List.of(p(0, 10, 12), p(12, 10, 12)), bend, 1, CURVES);
            assertTrue(all.containsKey(new Cell(6, 10 + bend, 6)), "its middle is not at " + (10 + bend));
            for (int x = 0; x <= 12; x++) assertTrue(all.containsKey(new Cell(x, 10, 0)) && all.containsKey(new Cell(x, 10, 12)));
        }
    }

    @Test
    void thickerIsOnTheInside() {
        var a = List.of(p(0, 10, 0), p(12, 10, 0));
        var b = List.of(p(0, 10, 12), p(12, 10, 12));
        var thin = cells(a, b, 0, 1, CURVES).keySet();
        var all = cells(a, b, 0, 3, CURVES).keySet();
        assertTrue(all.containsAll(thin));
        assertEquals(thin.size() * 3, all.size());
        assertTrue(all.stream().allMatch(c -> c.y >= 8 && c.y <= 10), "it grew outwards");
    }

    @Test
    void whatGoesAllAroundIsTight() {
        var r = new Random(5);
        int tried = 0;
        for (int i = 0; i < 400; i++) {
            int n = 3 + r.nextInt(5), m = 1 + r.nextInt(6), h = 3 + r.nextInt(14);
            var a = new ArrayList<double[]>();
            var b = new ArrayList<double[]>();
            double turn = r.nextDouble() * 6;
            for (int j = 0; j < n; j++) {
                double g = j * Math.PI * 2 / n, q = 6 + r.nextInt(10);
                a.add(p(Math.round(q * Math.cos(g)), 0, Math.round(q * Math.sin(g))));
            }
            for (int j = 0; j < m; j++) { // the other way round every second time, and begun anywhere; or only a ridge, or a tip
                double g = turn + j * Math.PI * 2 / m * (i % 2 == 0 ? 1 : -1), q = m < 3 ? r.nextInt(4) : 5 + r.nextInt(10);
                b.add(p(Math.round(q * Math.cos(g)), h, Math.round(q * Math.sin(g))));
            }
            var all = cells(a, b, r.nextInt(4) == 0 ? r.nextInt(5) : 0, 1 + r.nextInt(3) / 2, i % 3 == 0 ? BOX : LOOP).keySet();
            assertEquals(1, pieces(all), "number " + i);
            if (all.contains(new Cell(0, 1, 0))) continue;
            tried++;
            assertTrue(tight(all, h), "number " + i + " is open");
        }
        assertTrue(tried > 200, "only " + tried);
    }

    @Test
    void nothingHangsLoose() {
        var r = new Random(8);
        for (int i = 0; i < 600; i++) {
            int n = 2 + r.nextInt(4), m = 1 + r.nextInt(5);
            var a = new ArrayList<double[]>();
            var b = new ArrayList<double[]>();
            for (int j = 0; j < n; j++) a.add(p(j * 8 + r.nextInt(5), r.nextInt(12), r.nextInt(8)));
            for (int j = 0; j < m; j++) b.add(p(j * 8 + r.nextInt(5), r.nextInt(20), 10 + r.nextInt(12)));
            assertEquals(1, pieces(cells(a, b, r.nextInt(3) == 0 ? r.nextInt(15) - 7 : 0, 1, i % 2 == 0 ? CURVES : CORNERS).keySet()), "number " + i);
        }
    }

    /** However large, it stops where every shape does. */
    @Test
    void itHasAnEnd() {
        var n = new int[1];
        Loft.each(List.of(p(0, 0, 0), p(3000, 0, 0)), List.of(p(0, 0, 3000), p(3000, 0, 3000)), 0, 1, CURVES, (x, y, z, part) -> n[0]++);
        assertTrue(n[0] <= Shape.MOST, n[0] + " blocks");
    }
}
