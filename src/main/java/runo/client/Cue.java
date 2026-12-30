package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import runo.Runo;

/**
 * What the hand does, as a picture: a mouse with the button that counts lit, or the cap of a key, and a sign for how. Which button or key it is, the
 * settings of the game say, never this.
 *
 * @param sneak  with the key to sneak held
 * @param key    what goes down; null for the wheel
 * @param how    and what is done with it
 * @param during what is already held meanwhile
 * @param where  on what, or null where it does not matter
 * @param digits the keys 1 to 9 do the same
 */
record Cue(boolean sneak, @Nullable KeyMapping key, How how, @Nullable KeyMapping during, @Nullable Where where, boolean digits) {
    enum How { CLICK, HOLD, DRAG, PULL, PUSH, WHEEL, BOTH }

    enum Where { POINT, LINE, LAST, FIRST, BESIDE, DRAWN }

    /** How it is drawn on something dark, and on paper. */
    enum Ink {
        NIGHT(0xFFC94A, 0xEFE0BD, 0x3A2417, 0xFFFFFF), PAPER(0x8E4A12, 0xF6E8C4, 0x3A2417, 0x8E7054);

        /** The last one is how much of its light the mouse keeps: its rim would be lost on paper. */
        final int sign, face, letter, mouse;

        Ink(int sign, int face, int letter, int mouse) {
            this.sign = sign;
            this.face = face;
            this.letter = letter;
            this.mouse = mouse;
        }
    }

    private static final ResourceLocation TEX = Runo.id("textures/gui/keys.png");
    static final int MOUSE = 11, HIGH = 12, SPOT = 9;
    /** The room for the sign, with the gap before it. */
    static final int SIGN = 8;
    private static final int LONGEST = 40, LIT = 0xFFB52E;
    static final String DIGITS = "1-9";

    // ---- making one

    static Cue of(KeyMapping key, How how) {
        return new Cue(false, key, how, null, null, false);
    }

    static Cue use(How how) {
        return of(Minecraft.getInstance().options.keyUse, how);
    }

    static Cue hit(How how) {
        return of(Minecraft.getInstance().options.keyAttack, how);
    }

    static Cue wheel() {
        return new Cue(false, null, How.WHEEL, null, null, false);
    }

    Cue sneaking() {
        return new Cue(true, key, how, during, where, digits);
    }

    Cue on(Where at) {
        return new Cue(sneak, key, how, during, at, digits);
    }

    /** While the button that draws is held. */
    Cue drawing() {
        return new Cue(sneak, key, how, Minecraft.getInstance().options.keyUse, where, digits);
    }

    Cue orDigits() {
        return new Cue(sneak, key, how, during, where, true);
    }

    /** Whether there is a key for all of it: where one has none, there is nothing to tell. */
    boolean works() {
        return (key == null || !key.isUnbound()) && (during == null || !during.isUnbound()) && (!sneak || !Minecraft.getInstance().options.keyShift.isUnbound());
    }

    // ---- in words, where nothing can be drawn

    /** As a sentence begins: which key, and how. */
    String told() {
        MutableComponent c = Component.empty();
        if (sneak) c.append(Words.key(Minecraft.getInstance().options.keyShift)).append(" + ");
        if (during != null) c.append(Words.key(during)).append(" + ");
        if (digits) c.append(DIGITS + ", ");
        var one = key == null ? Component.translatable("runo.button.wheel") : Words.key(key);
        return Hud.capital(c.append(switch (how) {
            case CLICK, WHEEL -> one;
            case HOLD, PULL, PUSH, BOTH -> Component.translatable("runo.cue.hold", one);
            case DRAG -> Component.translatable("runo.cue.drag", one);
        }).append(where == Where.LAST ? Component.literal(", ").append(Component.translatable("runo.cue.last")) : Component.empty()).getString());
    }

    // ---- as a picture

    /** Which button of the mouse that is, 0 to 2, or -1 for a key. */
    private static int button(@Nullable KeyMapping k) {
        if (k == null) return 2;
        var i = k.getKey();
        return i.getType() == InputConstants.Type.MOUSE && i.getValue() < 3 && Words.with(k).isEmpty() ? i.getValue() : -1;
    }

    /** How wide the keys are, without the sign after them. */
    int wide(Font f) {
        int w = 0;
        if (sneak) w += keys(f, Minecraft.getInstance().options.keyShift) + 2;
        if (during != null && !(button(during) >= 0 && button(key) >= 0)) w += keys(f, during) + 2;
        if (digits) w += cap(f, DIGITS) + 6;
        return w + keys(f, key);
    }

    /** How wide what stands for that key is: a mouse, or a cap, with another before it when the two go together. */
    static int keys(Font f, @Nullable KeyMapping k) {
        if (button(k) >= 0) return MOUSE;
        var with = Words.with(k);
        return (with.isEmpty() ? 0 : cap(f, with) + 2) + cap(f, Words.alone(k).getString());
    }

    private static int cap(Font f, String name) {
        return Mth.clamp(f.width(name) + 5, MOUSE, LONGEST);
    }

    /**
     * Its left upper corner is there, and it is {@link #HIGH} high.
     *
     * @param lit  whether it is being done now
     * @param spun how long ago the wheel was turned for it, in seconds
     * @param way  and which way: 1 away from the hand
     */
    void draw(GuiGraphics g, Font f, int x, int y, boolean lit, float spun, int way, float a, Ink ink) {
        if (a < 0.04f) return;
        if (sneak) {
            var k = Minecraft.getInstance().options.keyShift;
            x += keys(g, f, k, x, y, Hints.down(k), a, ink) + 2;
        }
        boolean both = during != null && button(during) >= 0 && button(key) >= 0;
        if (during != null && !both) x += keys(g, f, during, x, y, Hints.down(during), a, ink) + 2;
        if (digits) {
            x += cap(g, f, DIGITS, x, y, lit && spun > 1, a, ink) + 2;
            for (int i = 0; i < 5; i++) g.fill(x + 2 - i / 2, y + 3 + i, x + 3 - i / 2, y + 4 + i, Light.fade(ink.sign, 0.6f * a)); // or
            x += 4;
        }
        if (both) mouse(g, x, y, button(key), lit, spun, way, a, button(during), Hints.down(during), ink);
        else keys(g, f, key, x, y, lit && (!digits || spun < 1), spun, way, a, ink);
        x += keys(f, key);
        sign(g, how, x + 1, y + 3, spun, way, a, lit, ink);
    }

    static int keys(GuiGraphics g, Font f, @Nullable KeyMapping k, int x, int y, boolean lit, float a, Ink ink) {
        return keys(g, f, k, x, y, lit, 9, 0, a, ink);
    }

    /** What stands for one key. Returns how wide it is. */
    private static int keys(GuiGraphics g, Font f, @Nullable KeyMapping k, int x, int y, boolean lit, float spun, int way, float a, Ink ink) {
        int b = button(k);
        if (b >= 0) {
            mouse(g, x, y, b, lit, spun, way, a, -1, false, ink);
            return MOUSE;
        }
        var with = Words.with(k);
        int from = x;
        if (!with.isEmpty()) x += cap(g, f, with, x, y, lit, a, ink) + 2;
        return x + cap(g, f, Words.alone(k).getString(), x, y, lit, a, ink) - from;
    }

    /** The mouse, one button lit, or two when one of them is held while the other is used. Pressed, it goes down with the finger. */
    private static void mouse(GuiGraphics g, int x, int y, int button, boolean lit, float spun, int way, float a, int other, boolean held, Ink ink) {
        if (lit && button < 2 || held) y++;
        tint(ink.mouse, a, g);
        g.blit(TEX, x, y, 0, 0, MOUSE, HIGH, 128, 32);
        tint(0xFFFFFF, a, g);
        if (other >= 0) g.blit(TEX, x, y, 12 * (1 + other + (held ? 3 : 0)), 0, MOUSE, HIGH, 128, 32);
        g.blit(TEX, x, y, 12 * (1 + button + (lit ? 3 : 0)), 0, MOUSE, HIGH, 128, 32);
        g.setColor(1, 1, 1, 1);
        if (button != 2) return;
        // A notch of the wheel, that goes along with it.
        int notch = spun < 0.3f ? Math.floorMod(1 - way * (int) (spun * 20), 4) : 1;
        g.fill(x + 4, y + 2 + notch, x + 7, y + 3 + notch, Light.fade(0x7A3F12, a));
    }

    private static void sign(GuiGraphics g, How how, int x, int y, float spun, int way, float a, boolean lit, Ink ink) {
        if (how == How.CLICK) return;
        int rgb = lit && ink == Ink.NIGHT ? 0xFFF3C4 : ink.sign;
        if (how != How.WHEEL && how != How.BOTH) {
            tint(rgb, a, g);
            g.blit(TEX, x, y, (how.ordinal() - 1) * 8, 14, 7, 7, 128, 32);
        } else for (int up = 1; up >= -1; up -= 2) { // the one it was turned to goes a little farther
            boolean now = how == How.WHEEL && spun < 0.25f && way == up;
            tint(now ? 0xFFF3C4 : rgb, now || how == How.BOTH || spun >= 0.25f ? a : 0.45f * a, g);
            g.blit(TEX, x, y - (now ? up : 0), up > 0 ? 32 : 40, 14, 7, 7, 128, 32);
        }
        g.setColor(1, 1, 1, 1);
    }

    private static void tint(int rgb, float a, GuiGraphics g) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend(); // whatever was filled or written before turned it off, and a picture would not fade
        g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, a);
    }

    /** The picture of the place it is done on. */
    static void spot(GuiGraphics g, Where at, int x, int y, float a) {
        if (a < 0.04f) return;
        tint(0xFFFFFF, a, g);
        g.blit(TEX, x, y, at.ordinal() * 10, 22, SPOT, SPOT, 128, 32);
        g.setColor(1, 1, 1, 1);
    }

    /** The cap of a key, with what is written on it. Down, it sinks into the board and warms up. */
    private static int cap(GuiGraphics g, Font f, String name, int x, int y, boolean lit, float a, Ink ink) {
        int w = cap(f, name), d = lit ? 1 : 0, top = y + d;
        g.fill(x + 1, y + 1 + d, x + w - 1, y + 12, Light.fade(0x5A3A20, a));
        g.fill(x, y + 2 + d, x + w, y + 11, Light.fade(0x5A3A20, a));
        g.fill(x + 1, top, x + w - 1, top + 10, Light.fade(lit ? 0xFFF3C4 : 0xB98F55, a));
        g.fill(x, top + 1, x + w, top + 9, Light.fade(lit ? 0xFFF3C4 : 0xB98F55, a));
        g.fill(x + 1, top + 1, x + w - 1, top + 9, Light.fade(lit ? LIT : ink.face, a));
        float k = Math.min(1, (LONGEST - 4f) / Math.max(1, f.width(name)));
        g.pose().pushPose();
        g.pose().translate(x + (w - (f.width(name) - 1) * k) / 2, top + 1 + (1 - k) * 4, 0);
        g.pose().scale(k, k, 1);
        if (a > 0.05f) g.drawString(f, name, 0, 0, Light.fade(ink.letter, a), false);
        g.pose().popPose();
        return w;
    }
}
