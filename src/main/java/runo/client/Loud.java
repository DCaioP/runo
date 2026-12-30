package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;
import runo.Config;

import java.util.HashMap;
import java.util.Map;

/**
 * How loud the mod is: what was chosen in the book, and how much of it is left for what one has been hearing all the time. A sound that comes again and again
 * steps back a little each time, and is itself again after some silence.
 */
final class Loud implements Reading.Foot {
    /** Ticks in which what was heard counts for a third of it; how many times in a row are nothing yet; and how much each one after that takes away. */
    private static final float FADES = 400, FREE = 3, EACH = 0.06f;
    /** No sound goes lower than that by being repeated. What the land does while a work goes on says how it goes, and stays clearer. */
    private static final float LEAST = 0.42f, WORK = 0.6f;

    private static final class Heard {
        float times;
        long at;
    }

    private static final Map<String, Heard> HEARD = new HashMap<>();

    private Loud() {}

    /** The two that can be set, with the switch that each had before there was any more to choose. */
    private enum Of {
        SOUNDS("sounds", Config.SOUNDS, Config.SOUND_VOLUME), MUSIC("music", Config.MUSIC, Config.MUSIC_VOLUME);

        final String key;
        final BooleanValue on;
        final IntValue loud;
        /** When it was last changed, for the bars to jump. */
        double changed = -10;
        /** What was chosen just now, or -1. The game reads the file again each time it was written, and until then may say what it was before. */
        private int wanted = -1;
        private long since;
        private boolean unsaved;

        Of(String key, BooleanValue on, IntValue loud) {
            this.key = key;
            this.on = on;
            this.loud = loud;
        }

        int now() {
            return wanted >= 0 ? wanted : on.get() ? loud.get() : 0;
        }

        int steps() {
            return Math.round(now() / 10f);
        }

        void choose(int to) {
            wanted = to;
            on.set(to > 0);
            if (to > 0) loud.set(to);
            since = ClientBook.ticks;
            unsaved = true;
        }

        void save() {
            if (!unsaved) return;
            unsaved = false;
            since = ClientBook.ticks;
            on.set(wanted > 0);
            if (wanted > 0) loud.set(wanted);
            loud.save(); // the whole file
        }
    }

    static float sounds() {
        return Of.SOUNDS.now() / 100f;
    }

    static float music() {
        return Of.MUSIC.now() / 100f;
    }

    /** What was chosen is kept once the hand is still. */
    static void tick() {
        for (var o : Of.values()) {
            if (o.wanted < 0) continue;
            if (o.unsaved && ClientBook.ticks - o.since > 15) o.save();
            else if (!o.unsaved && ClientBook.ticks - o.since > 60) o.wanted = -1;
        }
    }

    /** How much is left of a sound that is about to be heard, from 1 down, and that it was heard once more. */
    static float worn(String name) {
        String of = family(name);
        var h = HEARD.computeIfAbsent(of, k -> new Heard());
        float left = worn(of, h);
        h.times = count(h) + 1;
        h.at = ClientBook.ticks;
        return left;
    }

    /** The same without hearing it. */
    static float wear(String name) {
        String of = family(name);
        var h = HEARD.get(of);
        return h == null ? 1 : worn(of, h);
    }

    private static float worn(String of, Heard h) {
        return Math.max(of.startsWith("work") ? WORK : LEAST, 1 / (1 + EACH * Math.max(0, count(h) - FREE)));
    }

    private static float count(Heard h) {
        return h.times * (float) Math.exp(-Math.max(0, ClientBook.ticks - h.at) / FADES);
    }

    /** All the recordings of a sound are one, and so are the voices of the runes and the instruments: it is the same thing that comes again. */
    private static String family(String name) {
        for (var s : new String[]{"grimoire.draw", "grimoire.brush", "grimoire.tone", "grimoire.leaf", "grimoire.far", "work.start"}) if (name.startsWith(s)) return s;
        return name.replaceFirst("\\.\\d+$", "").replaceFirst("_wide$", "");
    }

    /** Another world, or none. */
    static void clear() {
        HEARD.clear();
        for (var o : Of.values()) o.save();
    }

    // ---- in the book

    /** Under the language, on the left leaf. */
    static void write(Reading r) {
        r.foot(0, new Loud());
    }

    /** From the foot of the leaf up to the title, to the first of the two, and from one to the other; and one bar of it. */
    private static final int HIGH = 86, FIRST = 68, NEXT = 35, STEP = 11, BARS = 10, HALF = Reading.WIDE / 2;

    /** Which of the two is there, or null. */
    @org.jetbrains.annotations.Nullable
    private static Of over(int x, int y, double mx, double my) {
        if (mx < x - HALF - 2 || mx >= x + HALF + 2) return null;
        for (var o : Of.values()) if (my >= y - FIRST + o.ordinal() * NEXT && my < y - FIRST + o.ordinal() * NEXT + 27) return o;
        return null;
    }

    @Override
    public void draw(GuiGraphics g, int x, int y, int mx, int my) {
        var font = Minecraft.getInstance().font;
        int left = x - HALF;
        var title = Component.translatable("runo.screen.loud");
        g.drawString(font, title, left, y - HIGH, Reading.RUST, false);
        g.fill(left, y - HIGH + 11, left + 2 * HALF, y - HIGH + 12, 0x50A05A32);
        var on = over(x, y, mx, my);
        double t = Light.time();
        for (var o : Of.values()) {
            int top = y - FIRST + o.ordinal() * NEXT, n = o.steps();
            boolean near = o == on;
            g.drawString(font, Component.translatable("runo.screen.loud." + o.key), left, top, near ? Reading.RUST : Reading.INK, false);
            var said = n == 0 ? Component.translatable("runo.screen.loud.off") : Component.literal(n * 10 + "%");
            g.drawString(font, said, left + 2 * HALF - font.width(said), top, n == 0 ? Reading.RUST : Reading.FAINT, false);
            float jump = (float) Math.max(0, 1 - (t - o.changed) / 0.7);
            for (int i = 0; i < BARS; i++) {
                boolean lit = i < n, here = near && mx >= left + i * STEP - 1 && mx < left + (i + 1) * STEP - 1;
                float wave = lit ? (0.6f + 2.4f * jump) * Mth.sin((float) (t * (2.2 + 7 * jump) - i * 0.7)) : 0; // like strings, and more so when touched
                int high = Mth.clamp(Math.round(4 + i * 0.9f + wave), 2, 15), at = left + i * STEP, foot = top + 26;
                g.fill(at, foot - high, at + 7, foot, lit ? 0xFFC8641A : 0xFFD9C39A);
                if (lit) g.fill(at, foot - high, at + 7, foot - high + 1, 0xFFFFC94A);
                if (here) g.fill(at, foot + 1, at + 7, foot + 2, Reading.RUST);
            }
        }
    }

    @Override
    public boolean click(int x, int y, double mx, double my) {
        var o = over(x, y, mx, my);
        if (o == null) return false;
        int to = Mth.clamp((int) Math.floor((mx - (x - HALF) + 1) / STEP) + 1, 1, BARS);
        set(o, to == 1 && o.steps() == 1 ? 0 : to); // the last bar goes out when it is touched again
        return true;
    }

    @Override
    public boolean scroll(int x, int y, double mx, double my, int by) {
        var o = over(x, y, mx, my);
        if (o == null) return false;
        set(o, Mth.clamp(o.steps() + by, 0, BARS));
        return true;
    }

    /** What is chosen is heard at once, as loud as it is going to be. */
    private static void set(Of o, int steps) {
        o.changed = Light.time();
        if (steps != o.steps()) o.choose(steps * 10);
        HEARD.clear();
        if (steps == 0) return;
        if (o == Of.SOUNDS) Chime.note(steps - 2, 0.9f);
        else if (Config.SOUNDS.get() && !Music.on()) Chime.sample(steps - 2);
    }
}
