package runo.core;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * From one kind of a mix to the next, in the order they were picked. Where two of them meet there is no stripe: grains of the one come up in the other, a few
 * at first and then more of them, as when two heaps of gravel run together. It begins with the first kind alone and ends with the last one alone.
 */
public final class Blend {
    /** How much two kinds that are neighbours run into each other: 1, only where they meet, to this, all the way from the middle of one to the middle of the other. */
    public static final int MOST = 8, PLAIN = 5;

    private Blend() {}

    /**
     * Which of the mix goes there.
     *
     * @param mix  each kind as many times in a row as it has parts: one with more of them is a broader band
     * @param way  how far along the way, from 0 to 1
     */
    public static <S> S pick(List<S> mix, double way, int much, int x, int y, int z) {
        return mix.get(Math.min(mix.size() - 1, first(mix, band(mix, way, much, grain(x, y, z), HeightMath.noise(x * 0.43 + y * 0.31, z * 0.43 - y * 0.27, 5021) - 0.5))));
    }

    /**
     * Which kind goes there, counted from the first.
     *
     * @param grain chance, from 0 up to 1
     * @param drift from -0.5 to 0.5, and nearly the same for places close together: here the one goes farther, and there the other, so that grains gather
     */
    static <S> int band(List<S> mix, double way, int much, double grain, double drift) {
        var parts = parts(mix);
        double all = mix.size(), edge = 0, at = Mth.clamp(way, 0, 1);
        int last = parts.size() - 1;
        for (int k = 0; k < last; k++) {
            edge += parts.get(k) / all;
            // The first and the last give way up to their very end, and the ones between them up to their middle.
            double share = (double) Mth.clamp(much, 1, MOST) / MOST, before = parts.get(k) / all * (k == 0 ? 1 : 0.5) * share, after = parts.get(k + 1) / all * (k + 1 == last ? 1 : 0.5) * share;
            double t = Mth.clamp(0.5 + 0.5 * (at - edge) / (at < edge ? before : after), 0, 1);
            t = Mth.clamp(t + drift * 2 * t * (1 - t), 0, 1);
            if (grain >= t * t * (3 - 2 * t)) return k;
        }
        return last;
    }

    /** Where in the mix that kind begins. */
    private static <S> int first(List<S> mix, int kind) {
        int at = 0;
        var parts = parts(mix);
        for (int k = 0; k < kind; k++) at += parts.get(k);
        return at;
    }

    private static <S> List<Integer> parts(List<S> mix) {
        var out = new ArrayList<Integer>();
        for (int i = 0; i < mix.size(); i++) {
            if (i > 0 && mix.get(i).equals(mix.get(i - 1))) out.set(out.size() - 1, out.get(out.size() - 1) + 1);
            else out.add(1);
        }
        return out;
    }

    /** A chance that belongs to the place: the same whoever asks. */
    static double grain(int x, int y, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h = (h ^ h >>> 31) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 29) * 0x94D049BB133111EBL;
        return (h >>> 11) * 0x1.0p-53;
    }
}
