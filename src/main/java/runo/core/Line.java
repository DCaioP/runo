package runo.core;

/**
 * How a line goes from one of its points to the next, and what else there is to say of it besides where they are. It is the same for a trail, a river, and
 * the lines and walls of the compass.
 *
 * @param style {@link #STRAIGHT}, {@link #DASHED} and {@link #LOOP}, added up
 * @param held  one bit for each point that somebody raised or sank: there the way is as high as the point, whatever the land does
 * @param mix   0 when its blocks lie by chance, and else how much they run into each other as they change from the first to the last along it: see {@link Blend}
 * @param split of a sheet, which goes from one line to another: how many of the points are of the first line, or 0 when that is not told yet; see {@link Loft}
 */
public record Line(int style, int held, int mix, int split) {
    /** With a corner in every point; in pieces; and back to where it began. */
    public static final int STRAIGHT = 1, DASHED = 2, LOOP = 4;
    public static final Line PLAIN = new Line(0, 0);
    /** Blocks of a piece, and of the gap after it. */
    public static final int ON = 3, OFF = 2;

    public Line {
        style &= STRAIGHT | DASHED | LOOP;
        mix = net.minecraft.util.Mth.clamp(mix, 0, Blend.MOST);
        split = Math.max(0, split);
    }

    public Line(int style, int held) {
        this(style, held, 0);
    }

    public Line(int style, int held, int mix) {
        this(style, held, mix, 0);
    }

    public boolean straight() {
        return (style & STRAIGHT) != 0;
    }

    public boolean dashed() {
        return (style & DASHED) != 0;
    }

    public boolean loop() {
        return (style & LOOP) != 0;
    }

    public boolean holds(int point) {
        return (held >> point & 1) != 0;
    }

    /** Whether there is anything so far along it. It begins with a piece and ends with one, and around a loop they are all alike. */
    public boolean on(double gone, double all, boolean closed) {
        if (!dashed()) return true;
        double whole = closed ? all : all + 1 - ON; // without the last piece
        int n = (int) Math.round(whole / (ON + OFF));
        if (n < 1 || closed && n < 2) return true;
        double period = whole / n, at = gone + (closed ? ON / 2.0 : 0.5);
        return (at % period + period) % period < ON + 1e-6;
    }
}
