package runo.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LineTest {
    private static final List<double[]> BENDS = List.of(new double[]{0, 0, 0}, new double[]{14, 3, 4}, new double[]{17, 18, -2}, new double[]{-2, 15, 1});

    private static List<int[]> cells(Shape.Kind k, List<double[]> points, int high, int thick, Line how) {
        var all = new ArrayList<int[]>();
        Shape.chain(k, points, high, thick, false, how, (x, y, z, part) -> all.add(new int[]{x, y, z}));
        assertEquals(all.size(), all.stream().map(java.util.Arrays::toString).distinct().count(), "none two times");
        return all;
    }

    /** How many separate pieces there are, where blocks that touch by a corner are together. */
    private static int pieces(List<int[]> cells) {
        var left = new HashSet<List<Integer>>();
        for (var c : cells) left.add(List.of(c[0], c[1], c[2]));
        int n = 0;
        while (!left.isEmpty()) {
            n++;
            var next = new java.util.ArrayDeque<List<Integer>>();
            next.add(left.iterator().next());
            left.remove(next.peek());
            while (!next.isEmpty()) {
                var c = next.poll();
                for (int i = 0; i < 27; i++) {
                    var q = List.of(c.get(0) + i % 3 - 1, c.get(1) + i / 3 % 3 - 1, c.get(2) + i / 9 - 1);
                    if (left.remove(q)) next.add(q);
                }
            }
        }
        return n;
    }

    @Test
    void goesThroughEveryPoint() {
        for (int style = 0; style < 8; style++) {
            if ((style & Line.DASHED) != 0) continue;
            for (int thick : new int[]{1, 3}) {
                var all = cells(Shape.Kind.LINE, BENDS, 0, thick, new Line(style, 0));
                for (var p : BENDS) assertTrue(all.stream().anyMatch(c -> c[0] == p[0] && c[2] == p[1] && c[1] == p[2]), "misses " + java.util.Arrays.toString(p) + " in " + style);
                assertEquals(1, pieces(all), "a hole in " + style);
            }
        }
    }

    @Test
    void closes() {
        for (int style : new int[]{Line.LOOP, Line.LOOP | Line.STRAIGHT}) {
            var line = cells(Shape.Kind.LINE, BENDS, 0, 1, new Line(style, 0));
            for (var c : line) { // take any block away and what is left is still one piece: there is no end anywhere
                var rest = new ArrayList<>(line);
                rest.remove(c);
                assertEquals(1, pieces(rest), "open at " + java.util.Arrays.toString(c));
            }
            var wall = cells(Shape.Kind.WALL, BENDS.stream().map(p -> new double[]{p[0], p[1], 0}).toList(), 4, 1, new Line(style, 0));
            assertEquals(0, wall.size() % 4, "as tall everywhere");
        }
    }

    @Test
    void isInPieces() {
        var line = cells(Shape.Kind.LINE, List.of(new double[]{0, 0, 0}, new double[]{32, 0, 0}), 0, 1, new Line(Line.DASHED, 0));
        assertTrue(line.stream().anyMatch(c -> c[0] == 0) && line.stream().anyMatch(c -> c[0] == 32), "from end to end");
        assertEquals(7, pieces(line));
        assertTrue(line.size() >= 18 && line.size() <= 24, "about three of five: " + line.size());
        int around = pieces(cells(Shape.Kind.LINE, BENDS, 0, 1, new Line(Line.DASHED | Line.LOOP, 0)));
        assertTrue(around >= 11 && around <= 16, "around it: " + around);
        assertEquals(1, pieces(cells(Shape.Kind.LINE, List.of(new double[]{0, 0, 0}, new double[]{5, 0, 0}), 0, 1, new Line(Line.DASHED, 0))), "a short one is whole");
    }

    @Test
    void hangsFromPointToPoint() {
        var rope = new ArrayList<int[]>();
        Shape.chain(Shape.Kind.LINE, List.of(new double[]{0, 0, 9}, new double[]{12, 0, 9}, new double[]{24, 0, 9}), 3, 1, true, Line.PLAIN, (x, y, z, part) -> rope.add(new int[]{x, y, z}));
        for (int x : new int[]{0, 12, 24}) assertTrue(rope.stream().anyMatch(c -> c[0] == x && c[1] == 9), "tied at " + x);
        for (int x : new int[]{6, 18}) assertTrue(rope.stream().anyMatch(c -> c[0] == x && c[1] == 6), "hangs at " + x);
        assertEquals(1, pieces(rope));
    }

    @Test
    void heightsDoNotSwing() {
        var gone = new double[81];
        for (int i = 0; i < gone.length; i++) gone[i] = i / 2.0;
        double[] at = {0, 10, 25, 40}, high = {5, 5, 12, 6};
        for (boolean flat : new boolean[]{false, true}) {
            var h = Curve.pass(at, high, gone, 0, flat);
            for (int i = 0; i < at.length; i++) assertEquals(high[i], h[(int) (at[i] * 2)], 1e-9);
            for (int i = 0; i <= 20; i++) assertEquals(5, h[i], 1e-9, "level at " + i);
            for (double v : h) assertTrue(v >= 5 - 1e-9 && v <= 12 + 1e-9, "swings to " + v);
        }
        var round = Curve.pass(new double[]{0, 20}, new double[]{3, 9}, gone, 40, false);
        assertEquals(3, round[80], 1e-9, "comes back as high as it left");
        assertEquals(round[20], round[60], 1e-9, "the same on either side");
    }

    @Test
    void aLoopHasNoEnd() {
        var flat = BENDS.stream().map(p -> new double[]{p[0], p[1]}).toList();
        var r = Curve.walked(flat, true);
        var line = r.line();
        assertEquals(0, Curve.far(line.get(0), line.get(line.size() - 1)), 1e-6);
        for (int i = 0; i < flat.size(); i++) assertTrue(Curve.far(flat.get(i), line.get(r.at()[i])) < 1.6, "point " + i + " is " + Curve.far(flat.get(i), line.get(r.at()[i])) + " off");
        var a = line.get(line.size() - 2);
        var b = line.get(0);
        var c = line.get(1);
        double turn = ((b[0] - a[0]) * (c[0] - b[0]) + (b[1] - a[1]) * (c[1] - b[1])) / Curve.far(a, b) / Curve.far(b, c);
        assertTrue(turn > 0.9, "no corner where it closes: " + turn);
    }

    @Test
    void howFarAlongItIsGoesFromTheFirstPointToTheLast() {
        for (var kind : new Shape.Kind[]{Shape.Kind.LINE, Shape.Kind.WALL}) {
            var part = new double[]{-1, 2, -1}; // the last one that was told, and the least and the most of all
            Shape.chain(kind, BENDS.stream().map(p -> new double[]{p[0], p[1], 0}).toList(), kind == Shape.Kind.WALL ? 1 : 0, 1, false, Line.PLAIN, (x, y, z, at) -> {
                assertTrue(at >= part[0] - 1e-9, kind + " goes back: " + part[0] + ", " + at);
                part[0] = at;
                part[1] = Math.min(part[1], at);
                part[2] = Math.max(part[2], at);
            });
            assertEquals(0, part[1], 1e-9);
            assertEquals(1, part[2], 1e-9);
        }
    }
}
