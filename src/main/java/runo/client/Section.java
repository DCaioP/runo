package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import runo.Config;
import runo.core.Husk;

/** A hill cut through its middle, on a leaf of the guide: it is raised full, then what nobody sees goes back to the bag, and its skin stays. */
final class Section {
    static final int HIGH = 56;
    private static final int[] HILL = {1, 1, 2, 4, 5, 6, 7, 7, 8, 7, 7, 5, 4, 3, 1, 1};
    private static final int CELL = 6, GRASS = 0x76AC48, EARTH = 0x866043, ROCK = 0x8B8B93;
    /** Seconds: when it is full, when the inside begins to go, how long that takes, and all of it together. */
    private static final double RISEN = 1.8, GOES = 2.6, TAKES = 1.1, ALL = 8;

    private Section() {}

    private static boolean earth(int x, int y) {
        return y < 0 || x >= 0 && x < HILL.length && y < HILL[x];
    }

    private static boolean inside(int x, int y) {
        for (int i = -Husk.THICK; i <= Husk.THICK; i++) for (int j = -Husk.THICK; j <= Husk.THICK; j++) if (Math.abs(i) + Math.abs(j) <= Husk.THICK && !earth(x + i, y + j)) return false;
        return true;
    }

    /** @param shown how much of it is on the paper already */
    static void draw(GuiGraphics g, int x0, int y0, int wide, float shown) {
        if (shown <= 0.02f) return;
        double t = Config.STEADY_LIGHT.get() ? GOES + TAKES + 1 : Light.time() % ALL;
        float out = shown * (float) Mth.clamp((ALL - t) * 2.5, 0, 1);
        int left = x0 + (wide - HILL.length * CELL) / 2, foot = y0 + HIGH - 7, n = 0;
        g.fill(left - 5, foot, left + HILL.length * CELL + 5, foot + 2, Light.fade(EARTH, shown));
        for (int x = 0; x < HILL.length; x++) for (int y = 0; y < HILL[x]; y++) {
            double comes = (y * 0.13 + Math.abs(x - HILL.length / 2.0) * 0.045), age = (t - comes) * 4;
            if (age <= 0) continue;
            float in = (float) Math.min(1, age), up = (1 - in) * -10, a = out * in;
            if (inside(x, y)) { // the top ones first
                double gone = (t - GOES - (HILL[HILL.length / 2] - y) * 0.09) / (TAKES * 0.4);
                if (gone >= 1) continue;
                if (gone > 0) {
                    a *= (float) (1 - gone);
                    up = (float) (-6 * gone * gone);
                }
            }
            n++;
            int px = left + x * CELL, py = foot - (y + 1) * CELL + Math.round(up), rgb = y == HILL[x] - 1 ? GRASS : HILL[x] - y > 4 ? ROCK : EARTH;
            g.fill(px, py, px + CELL, py + CELL, Light.fade(Light.mix(rgb, 0, 0.3f), a));
            g.fill(px, py, px + CELL - 1, py + CELL - 1, Light.fade(rgb, a));
        }
        var f = Minecraft.getInstance().font;
        g.drawString(f, String.valueOf(n), left + HILL.length * CELL + 5 - f.width(String.valueOf(n)), y0 + 1, t > GOES ? Reading.LEAF : Reading.FAINT, false);
        double lit = t - GOES - TAKES;
        if (lit <= 0) return;
        float glow = out * (float) Math.min(1, lit * 1.5) * (0.75f + 0.25f * Light.pulse(9, 0)); // somebody put a torch in there
        float cx = left + (HILL.length / 2 + 0.5f) * CELL, cy = foot - 5;
        Pen.mark(g, cx, cy, 17, 0, Light.DOT, Light.fade(Pen.AMBER, 0.55f * glow));
        Pen.flush(g);
        g.fill((int) cx - 1, (int) cy, (int) cx + 1, foot, Light.fade(0x6B4A2A, out));
        g.fill((int) cx - 1, (int) cy - 2, (int) cx + 1, (int) cy, Light.fade(0xFFD860, glow));
    }
}
