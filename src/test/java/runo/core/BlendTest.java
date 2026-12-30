package runo.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** From one kind to the next: it begins with the first and ends with the last, each has its room, and where two meet there is no stripe. */
class BlendTest {
    /** How much of a stretch of the way is of each kind. */
    private static double[] share(List<String> mix, List<String> kinds, int much, double from, double to) {
        var n = new double[kinds.size()];
        int all = 0;
        for (int x = (int) (from * 200); x < (int) (to * 200); x++) for (int z = 0; z < 60; z++, all++) n[kinds.indexOf(Blend.pick(mix, (x + 0.5) / 200, much, x, 64, z))]++;
        for (int i = 0; i < n.length; i++) n[i] /= all;
        return n;
    }

    @Test
    void theEndsArePure() {
        for (var mix : List.of(List.of("a", "b"), List.of("a", "b", "c"), List.of("a", "a", "a", "b", "c", "c"), List.of("a", "b", "c", "d", "e", "f")))
            for (int much = 1; much <= Blend.MOST; much++)
                for (int x = -20; x < 20; x++) for (int z = -20; z < 20; z++) {
                    assertEquals(mix.get(0), Blend.pick(mix, 0, much, x, 70, z));
                    assertEquals(mix.get(mix.size() - 1), Blend.pick(mix, 1, much, x, 70, z));
                }
    }

    @Test
    void oneAloneIsEverywhere() {
        for (double t = 0; t <= 1; t += 0.1) assertEquals("a", Blend.pick(List.of("a", "a"), t, 5, 3, 4, 5));
    }

    /** Each has as much of the way as it has parts, and there is less and less of the one before it. */
    @Test
    void eachHasItsRoom() {
        var kinds = List.of("a", "b", "c");
        for (int much = 1; much <= Blend.MOST; much++) {
            var all = share(List.of("a", "b", "c"), kinds, much, 0, 1);
            for (double s : all) assertEquals(1 / 3.0, s, 0.08, "much " + much);
            var broad = share(List.of("a", "b", "b", "c"), kinds, much, 0, 1);
            assertEquals(0.5, broad[1], 0.08);
            double last = 1;
            for (int i = 0; i < 10; i++) {
                double a = share(kinds, kinds, much, i / 10.0, (i + 1) / 10.0)[0];
                assertTrue(a <= last + 0.04, a + " after " + last);
                last = a;
            }
        }
    }

    /** The more it mixes, the longer both are there together; and at the least there is still no straight edge. */
    @Test
    void theEdgeIsSpeckled() {
        var mix = List.of("a", "b");
        double last = 0;
        for (int much = 1; much <= Blend.MOST; much++) {
            int both = 0;
            for (int i = 0; i < 50; i++) {
                double a = share(mix, mix, much, i / 50.0, (i + 1) / 50.0)[0];
                if (a > 0.02 && a < 0.98) both++;
            }
            assertTrue(both >= last && both > 0, both + " after " + last);
            last = both;
        }
        assertTrue(last > 35, "at the most it is mixed nearly everywhere: " + last);
    }
}
