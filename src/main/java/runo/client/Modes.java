package runo.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import runo.Runo;
import runo.book.Page;
import runo.core.HeightMath;
import runo.core.Line;

import java.util.ArrayList;
import java.util.List;

/**
 * The ways a page can work. A tap of the mode key goes on to the next one. Held, it opens them all as a fan: the wheel goes over them, a number
 * picks one, and the one in the middle of the light is what the rune does when the key is let go.
 */
final class Modes {
    private static final ResourceLocation SHEET = Runo.id("textures/gui/modes.png");
    /** The pictures of tools/art.py, in the same order: it checks. */
    private static final List<String> PICTURES = List.of("brush", "whole", "water", "dry", "wind1", "wind2", "wind3", "wind4", "wind5", "polish", "carve", "grow", "turn0", "turn1", "turn2", "turn3",
            "line", "wall", "floor", "box", "disc", "tower", "dome", "sphere", "cone", "ground", "bridge", "tunnel", "sow0", "sow1", "sow2", "mow", "fell", "rain0", "rain1", "rain2", "slide", "measure", "mirror", "quarters", "mix", "bands", "cliffs", "only",
            "level", "step2", "step3", "step4", "step6", "peak", "range", "mesa", "dune", "crater", "chip", "grove0", "grove1", "grove2", "ramp", "steps", "pave", "treads", "shave", "fill",
            "bent", "corner", "dashed", "unbroken", "loop", "open", "fade", "blend", "mixed", "sheet", "hollow", "full",
            "mask_auto", "mask_floor_only", "mask_cliff_only", "mask_all_of_it", "pairs", "brim", "dam");
    /** Milliseconds the key is down before the fan opens, and those it has to be open to have been seen. Not ticks: a game that lags runs many at once, and a tap would last as long as a hold. */
    private static final int HOLD = 240, SEEN = 160;
    private static final int WIDE = 24;

    /** One way to work: its picture, and what it is called. */
    record Mode(String picture, Component name) {}

    /** At the end of the trail's fan there is no way to work but a door: to the molds. */
    private static final String DOOR = "molds";
    /** Where the light stands when it is on what is no way to work, counted from the last one; or -1. */
    private static int extra = -1;
    /** Whether the fan was opened by a page that draws lines: then it also says how they go from point to point. */
    private static boolean lines;
    private static boolean down, sneaking, open;
    /** Pictures of the fan there have been, and the way it was opened on: what nobody saw was no fan. */
    private static int drawn, first;
    /** When the key went down, and when the fan opened. */
    private static long since, opened;
    /** How far the fan is open, now and a tick ago; and which page it was opened for. */
    private static float out, outBefore;
    @Nullable private static Page of;
    /** Where the light over the fan is, on its way to what was chosen. */
    private static float light;

    private Modes() {}

    static List<Mode> of(@Nullable Page p) {
        var l = new ArrayList<Mode>();
        if (p == null) return l;
        switch (p) {
            case PLUMB -> {
                for (int i = 0; i < 3; i++) l.add(new Mode(List.of("measure", "mirror", "quarters").get(i), Component.translatable("runo.mode.plumb." + i)));
            }
            case PLAIN -> {
                l.add(new Mode("level", Component.translatable("runo.mode.plain.0")));
                l.add(new Mode("shave", Component.translatable("runo.mode.plain.2")));
                l.add(new Mode("fill", Component.translatable("runo.mode.plain.3")));
                for (int n : Gesture.STEPS) l.add(new Mode("step" + n, Component.translatable("runo.mode.plain.1", n)));
            }
            case MOSS -> {
                for (int i = 0; i < 5; i++) l.add(new Mode(List.of("mix", "bands", "cliffs", "only", "fade").get(i), Component.translatable("runo.mode.moss." + i)));
            }
            case MOUNTAIN -> {
                for (int i = 0; i < 5; i++) l.add(new Mode(List.of("peak", "range", "mesa", "dune", "crater").get(i), Component.translatable("runo.mode.mountain." + i)));
            }
            case SPROUT, WELL -> {
                l.add(new Mode("brush", Component.translatable("runo.mode.brush")));
                l.add(new Mode("whole", Component.translatable("runo.mode.whole")));
            }
            case SLOPE -> {
                for (int i = 0; i < 2; i++) l.add(new Mode(List.of("ramp", "steps").get(i), Component.translatable("runo.mode.slope." + i)));
            }
            case RIVER -> {
                l.add(new Mode("water", Component.translatable("runo.mode.river.water")));
                l.add(new Mode("dry", Component.translatable("runo.mode.river.dry")));
            }
            case WIND -> {
                for (int i = 1; i <= HeightMath.STRONGEST; i++) l.add(new Mode("wind" + i, Component.translatable("runo.mode.wind", i, HeightMath.STRONGEST)));
            }
            case PEBBLE -> {
                for (int i = 0; i < 4; i++) l.add(new Mode(List.of("polish", "carve", "grow", "chip").get(i), Component.translatable("runo.mode.pebble." + i)));
            }
            case PLATE -> {
                for (int i = 0; i < 4; i++) l.add(new Mode("turn" + i, Component.translatable("runo.mode.turn", i * 90)));
                for (int i = 0; i < runo.core.Grove.WAYS; i++) l.add(new Mode("grove" + i, Component.translatable("runo.mode.grove." + i)));
            }
            case COMPASS -> {
                for (var k : runo.core.Shape.Kind.values()) if (!Lines.inHand() || Lines.sheet() == (k == runo.core.Shape.Kind.SHEET) && k.strung()) l.add(new Mode(k.name().toLowerCase(java.util.Locale.ROOT), Component.translatable("runo.mode.compass." + k.ordinal())));
            }
            case TRAIL -> {
                for (int i = 0; i < 5; i++) l.add(new Mode(List.of("ground", "bridge", "tunnel", "pave", "treads").get(i), Component.translatable("runo.mode.trail." + i)));
            }
            case SEED -> {
                for (int i = 0; i < 5; i++) l.add(new Mode(i < 3 ? "sow" + i : i == 3 ? "mow" : "fell", Component.translatable("runo.mode.seed." + i)));
            }
            case RAIN -> {
                for (int i = 0; i < 4; i++) l.add(new Mode(i < 3 ? "rain" + i : "slide", Component.translatable("runo.mode.rain." + i)));
            }
            case TIDE -> {
                for (int i = 0; i < 2; i++) l.add(new Mode(List.of("brim", "dam").get(i), Component.translatable("runo.mode.tide." + i)));
            }
            default -> { }
        }
        return l;
    }

    /** Which of them it is in. */
    static int at(Page p) {
        return switch (p) {
            case PLUMB -> Gesture.fold;
            case PLAIN -> Gesture.plain;
            case MOUNTAIN -> Gesture.heap;
            case MOSS -> Gesture.moss;
            case SPROUT, WELL -> Gesture.whole(p) ? 1 : 0;
            case SLOPE -> Gesture.ramp;
            case RIVER -> Gesture.dry ? 1 : 0;
            case WIND -> Gesture.wind - 1;
            case PEBBLE -> Gesture.sculpt;
            case PLATE -> Gesture.grove > 0 ? 3 + Gesture.grove : Gesture.turn;
            case COMPASS -> Lines.inHand() && Lines.sheet() ? 0 : Gesture.shape; // two lines are not made into one
            case TRAIL -> Gesture.way;
            case SEED -> Gesture.sown;
            case RAIN -> Gesture.rain;
            case TIDE -> Shore.walls ? 1 : 0;
            default -> 0;
        };
    }

    static void set(Page p, int i) {
        switch (p) {
            case PLUMB -> Gesture.fold = i;
            case PLAIN -> Gesture.plain = i;
            case MOUNTAIN -> Gesture.heap = i;
            case MOSS -> Gesture.moss = i;
            case SPROUT, WELL -> Gesture.whole = i == 1;
            case SLOPE -> Gesture.ramp = i;
            case RIVER -> Gesture.dry = i == 1;
            case WIND -> Gesture.wind = i + 1;
            case PEBBLE -> Gesture.sculpt = i;
            case PLATE -> {
                Gesture.grove = Math.max(0, i - 3);
                if (i < 4) Gesture.turn = i;
            }
            case COMPASS -> {
                if (Lines.inHand() && Lines.sheet()) return;
                if (Lines.inHand() && Gesture.shape != i) Gesture.wheel(0); // how tall a wall is says nothing of how far a line bends
                Gesture.shape = i;
            }
            case TRAIL -> {
                Gesture.way = i;
                Gesture.led = false;
            }
            case SEED -> Gesture.sown = i;
            case RAIN -> Gesture.rain = i;
            case TIDE -> Shore.walls = i == 1;
            default -> { }
        }
    }

    /** Goes over to another one, so many places on. */
    static void step(Page p, int by) {
        int n = of(p).size();
        if (n < 2) return;
        Lines.changing();
        set(p, Math.floorMod(at(p) + by, n));
    }

    /** For whatever raises the land: with nothing inside, or full again. */
    private static final String HOLLOW = "hollow", FULL = "full";

    /** What follows the ways to work: for lines, what they would be like instead of how they are; and at the very end the door. */
    private static List<Mode> extras(@Nullable Page p) {
        var l = new ArrayList<Mode>();
        if (lines) for (int what : toggles(p)) {
            boolean on = Lines.is(what);
            var name = what == Line.STRAIGHT ? on ? "bent" : "corner" : what == Line.DASHED ? on ? "unbroken" : "dashed" : what == Lines.BLEND ? on ? "mixed" : "blend" : on ? "open" : "loop";
            l.add(new Mode(name, Component.translatable("runo.mode.line." + name)));
        }
        if (Masks.has(p)) for (int i = 0; i < runo.core.Mask.WAYS; i++) l.add(new Mode(Masks.picture(i), Component.translatable("runo.mask.where", Component.translatable("runo.mask." + i))));
        if (Masks.has(p) && !ClientBook.pairs.to().isEmpty()) l.add(new Mode("pairs", Component.translatable(ClientBook.pairs.on() ? "runo.pairs.turn_off" : "runo.pairs.turn_on")));
        if (Gesture.raises(p)) {
            var name = Gesture.hollow(p) ? FULL : HOLLOW;
            l.add(new Mode(name, Component.translatable("runo.mode." + name)));
        }
        if (p == Page.TRAIL && Lines.own == null) l.add(new Mode(DOOR, Component.translatable("runo.mode.trail.molds")));
        return l;
    }

    private static List<Integer> toggles(@Nullable Page p) {
        var l = new ArrayList<Integer>();
        l.add(Line.STRAIGHT);
        if (Lines.dashes(p)) l.add(Line.DASHED);
        if (Lines.blends(p)) l.add(Lines.BLEND);
        if (Lines.first() > 2) l.add(Line.LOOP);
        return l;
    }

    /** All that is in the fan. */
    private static List<Mode> fan(@Nullable Page p) {
        var l = of(p);
        l.addAll(extras(p));
        return l;
    }

    /** Where the light of the fan stands. */
    private static int lit() {
        return extra >= 0 ? of(of).size() + extra : at(of);
    }

    private static void light(int i) {
        int n = of(of).size();
        extra = i < n ? -1 : i - n;
        set(of, extra < 0 ? i : first); // on the way to what comes after them the light went over all the others
    }

    // ---- the key

    /** Whether the fan has the wheel and the numbers. Once the key is up they are the bar's again, even before the next tick closes it. */
    static boolean isOpen() {
        return open && Keys.MODE.isDown();
    }

    /** Whether it is there at all, also in the moment before what was chosen is done. */
    static boolean up() {
        return open;
    }

    static void scroll(int by) {
        light(Math.floorMod(lit() - by, fan(of).size()));
        Chime.note(1 + lit() % 8, 0.5f);
        Motion.did(Motion.Act.WHEEL, by);
    }

    static void pick(int i) {
        if (i >= fan(of).size()) return;
        light(i);
        Chime.note(1 + i % 8, 0.5f);
    }

    /** Whether the key is down and nothing came of it yet: it may still be a tap, the fan, or what it does with the sneak key. */
    static boolean waits() {
        return down && !open && !sneaking;
    }

    /** Once a tick. {@code pressed}: the key went down since the last one, even if it is already up again. */
    static void tick(boolean pressed, boolean held, boolean sneak) {
        outBefore = out;
        var p = ClientBook.page();
        if (pressed && !down) {
            down = true;
            sneaking = false;
            since = net.minecraft.Util.getMillis();
        }
        if (waits() && sneak) { // there is no fan to wait for: it is done as the key goes down
            sneaking = true;
            Gesture.mode(true);
            Motion.did(Motion.Act.MODE);
        }
        if (open && (p != of || !ClientBook.open())) close(false);
        else if (down && held && !open && !sneaking && !Gesture.handling() && net.minecraft.Util.getMillis() - since >= HOLD && (of(p).size() > 1 || Lines.strung(p))) {
            Lines.aim(); // the line that is looked at, and not the next one
            Lines.changing();
            open = true;
            of = p;
            extra = -1;
            lines = Lines.strung(p);
            light = first = at(p);
            drawn = 0;
            opened = net.minecraft.Util.getMillis();
            Paper.play(runo.registry.ModRegistry.SOUND_PAGE.get(), 1.35f, 0.5f);
        }
        if (down && !held) {
            if (open && (drawn > 2 && net.minecraft.Util.getMillis() - opened > SEEN || lit() != first)) close(true);
            else if (!sneaking) {
                if (open) Lines.same();
                open = false;
                extra = -1;
                Gesture.mode(false);
                Motion.did(Motion.Act.MODE);
            }
            down = false;
        }
        out = Mth.clamp(out + (open ? 0.25f : -0.34f), 0, 1);
    }

    private static void close(boolean chosen) {
        open = false;
        if (chosen) Motion.did(Motion.Act.MODE);
        if (extra < 0 && at(of) == first || !chosen) Lines.same();
        if (chosen && extra >= 0) {
            var all = extras(of);
            var what = extra < all.size() ? all.get(extra).picture() : "";
            if (what.equals(DOOR)) MoldScreen.open();
            else if (what.equals(HOLLOW) || what.equals(FULL)) Gesture.hollow(of, what.equals(HOLLOW));
            else if (Masks.has(of)) Masks.take(extra);
            else if (extra < all.size()) Lines.toggle(toggles(of).get(extra));
        }
        extra = -1;
    }

    /** The game went to a screen: what was held is held no more. */
    static void forget() {
        if (open) Lines.same();
        down = open = false;
        extra = -1;
        out = outBefore = 0;
    }

    // ---- what it looks like

    static void draw(GuiGraphics g, Font f, float partial, int w, int h) {
        float k = Mth.lerp(partial, outBefore, out);
        if (k <= 0.01f || of == null) return;
        drawn++;
        k = 1 - (1 - k) * (1 - k);
        var all = fan(of);
        int n = all.size(), at = lit(), y0 = h / 2 + 40;
        float step = Math.min(WIDE, (w - 40f) / n), dt = Math.min(1, Motion.dt * 16);
        light += (at - light) * dt;
        for (int pass = 0; pass < 2; pass++) // the chosen one last, over its neighbours
            for (int i = 0; i < n; i++) {
                if (i == at != (pass == 1)) continue;
                float near = Math.max(0, 1 - Math.abs(i - light)), c = i - (n - 1) / 2f, x = w / 2f + c * step * k, y = y0 + c * c * 34f / Math.max(9, n * n) * k - 5 * near, size = (1 + 0.45f * near) * (0.4f + 0.6f * k);
                g.pose().pushPose();
                g.pose().translate(x, y, 50 + 20 * near);
                g.pose().scale(size, size, 1);
                g.setColor(1, 1, 1, k);
                g.blit(Hud.TEX, -11, -11, i == at ? 24 : 0, 0, 22, 22, 128, 64);
                float dim = 0.7f + 0.3f * near;
                g.setColor(dim, dim, dim, k);
                if (all.get(i).picture().equals(DOOR)) MoldScreen.sign(g, 0, 0, 17);
                else picture(g, all.get(i).picture(), -8, -8, 16);
                g.setColor(1, 1, 1, 1);
                g.pose().popPose();
            }
        if (k > 0.6f) {
            var name = all.get(at).name();
            int tw = f.width(name);
            g.pose().pushPose();
            g.pose().translate(0, 0, 90);
            g.fill(w / 2 - tw / 2 - 4, y0 + 17, w / 2 + tw / 2 + 4, y0 + 29, 0xA0140C0A);
            g.drawString(f, name, w / 2 - tw / 2, y0 + 19, 0xFFE6A0, true);
            g.pose().popPose();
        }
    }

    static void picture(GuiGraphics g, String name, int x, int y, int size) {
        int i = Math.max(0, PICTURES.indexOf(name));
        g.blit(SHEET, x, y, size, size, i % 8 * 32, i / 8 * 32, 32, 32, 256, 384);
    }
}
