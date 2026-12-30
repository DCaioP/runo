package runo.core;

import runo.Config;

/**
 * How fast a work goes. What is cut goes by the tools, and all the rest by the hourglasses: neither makes up for the other.
 *
 * @param cutting blocks cut a second with an iron tool; how many times that a tool is worth, {@link Rack#bite} says
 * @param placing blocks placed, painted or dried a second
 * @param lift    ticks that a building spends in the air while it moves
 */
public record Tempo(double cutting, double placing, int lift) {
    /** The least of it: any faster, and nobody would see it go. */
    private static final int SHORTEST = 24;

    /** @param cutting and {@code placing}: what a book or a stone does by itself, with nothing in it */
    public static Tempo of(int cutting, int placing, int glasses) {
        double haste = Config.haste(glasses);
        return new Tempo(cutting, placing * haste, Math.max(SHORTEST, (int) Math.round(Job.LIFT / Math.cbrt(haste))));
    }

    /** One pace for everything, whatever there is in the book: that of creative. */
    public static Tempo of(int all) {
        return new Tempo(all, all, SHORTEST);
    }

    /** Going back is twice as fast. */
    public Tempo back() {
        return new Tempo(cutting * 2, placing * 2, lift);
    }
}
