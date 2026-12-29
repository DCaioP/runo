package runo.core;

import org.junit.jupiter.api.Test;
import runo.core.Shape.Kind;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ShapeTest {
    private static Set<List<Integer>> of(Kind k, int dx, int dy, int dz, int high, int thick) {
        return of(k, dx, dy, dz, high, thick, false);
    }

    private static Set<List<Integer>> of(Kind k, int dx, int dy, int dz, int high, int thick, boolean hangs) {
        var s = new HashSet<List<Integer>>();
        Shape.each(k, dx, dy, dz, high, thick, hangs, (x, y, z) -> assertTrue(s.add(List.of(x, y, z)), k + " gives " + x + "," + y + "," + z + " twice"));
        return s;
    }

    @Test
    void aLineGoesFromEndToEndWithoutGaps() {
        var s = of(Kind.LINE, 9, 4, -6, 0, 1);
        assertEquals(10, s.size(), "one block for each step of its longest side");
        assertTrue(s.contains(List.of(0, 0, 0)) && s.contains(List.of(9, 4, -6)));
        for (int bend : new int[]{5, 12}) {
            for (boolean hangs : new boolean[]{false, true}) {
                var arch = of(Kind.LINE, 20, 0, 0, bend, 1, hangs);
                assertTrue(arch.contains(List.of(0, 0, 0)) && arch.contains(List.of(20, 0, 0)));
                assertEquals(hangs ? -bend : bend, arch.stream().mapToInt(c -> c.get(1)).reduce(0, (a, b) -> Math.abs(a) > Math.abs(b) ? a : b), "how far the middle goes");
                for (var c : arch) assertTrue(arch.stream().anyMatch(o -> !o.equals(c) && Math.abs(o.get(0) - c.get(0)) <= 1 && Math.abs(o.get(1) - c.get(1)) <= 1), "a gap at " + c);
            }
        }
    }

    @Test
    void aBoxIsFullOrOnlyItsWalls() {
        assertEquals(6 * 4 * 3, of(Kind.BOX, 5, 0, 3, 3, 0).size());
        var walls = of(Kind.BOX, 5, 0, 3, 3, 1);
        assertEquals((6 * 4 - 4 * 2) * 3, walls.size());
        assertFalse(walls.contains(List.of(2, 0, 1)), "open below");
        assertEquals(6 * 4, of(Kind.FLOOR, 5, 0, 3, 1, 0).size());
        assertEquals(of(Kind.BOX, 5, 0, 3, 3, 1).size(), of(Kind.BOX, -5, 0, -3, 3, 1).size(), "the same to every side");
    }

    @Test
    void roundOnesAreTheSameFromEverySide() {
        for (var k : List.of(Kind.DISC, Kind.TOWER, Kind.DOME, Kind.SPHERE, Kind.CONE))
            for (int r = 1; r < 14; r++)
                for (int thick = 0; thick < 3; thick++) {
                    int h = Math.max(4, Shape.natural(k, r));
                    int edge = r;
                    var s = of(k, r, 0, 0, h, thick);
                    assertFalse(s.isEmpty());
                    for (var c : s) {
                        assertTrue(s.contains(List.of(-c.get(2), c.get(1), c.get(0))), k + " " + r + " is not round");
                        assertTrue(c.get(1) >= 0 && c.get(1) < h);
                    }
                    assertTrue(s.stream().anyMatch(c -> c.get(0) == edge), k + " " + r + " reaches where it was asked");
                }
    }

    @Test
    void aShellHidesTheHollow() {
        for (var k : List.of(Kind.DOME, Kind.SPHERE, Kind.CONE)) {
            int r = 8, h = Shape.natural(k, r);
            var full = of(k, r, 0, 0, h, 0);
            var shell = of(k, r, 0, 0, h, 1);
            assertTrue(full.containsAll(shell) && shell.size() < full.size() * 2 / 3, k + ": " + shell.size() + " of " + full.size());
            // Nothing gets in through a face, but from below where it is open there.
            var seen = new HashSet<List<Integer>>();
            var queue = new java.util.ArrayDeque<List<Integer>>();
            queue.add(List.of(0, h + 1, 0));
            while (!queue.isEmpty()) {
                var c = queue.poll();
                if (Math.abs(c.get(0)) > r + 2 || Math.abs(c.get(2)) > r + 2 || c.get(1) < (k == Kind.SPHERE ? -2 : 0) || c.get(1) > h + 2 || shell.contains(c) || !seen.add(c)) continue;
                for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) queue.add(List.of(c.get(0) + d[0], c.get(1) + d[1], c.get(2) + d[2]));
            }
            for (var c : full) if (!shell.contains(c)) assertFalse(seen.contains(c), k + " leaks at " + c);
        }
    }

    @Test
    void aWallFollowsTheHeightOfItsEnds() {
        var s = of(Kind.WALL, 10, 5, 0, 3, 1);
        assertEquals(33, s.size());
        assertTrue(s.contains(List.of(0, 0, 0)) && s.contains(List.of(0, 2, 0)) && s.contains(List.of(10, 5, 0)) && s.contains(List.of(10, 7, 0)));
        assertTrue(of(Kind.WALL, 10, 0, 7, 3, 3).size() > of(Kind.WALL, 10, 0, 7, 3, 1).size() * 2);
    }

    @Test
    void whatIsTooLargeStops() {
        assertTrue(of(Kind.BOX, 500, 0, 500, 96, 0).size() <= Shape.MOST);
    }
}
