package runo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import runo.Config;

/**
 * Writes by itself. Every letter is born as a rune of light, changes its mind once or twice, and dries into ink; and when a leaf is turned the
 * letters come loose and fly away as the runes they were.
 */
final class Pen {
    static final int AMBER = 0xC8641A, EMBER = 0xFFA53A;
    private static final ResourceLocation RUNES = new ResourceLocation("minecraft", "alt");
    /** Seconds from rune to letter, and from letter to dry ink. */
    private static final float RUNE = 0.26f, DRY = 0.5f;

    private final Font font = Minecraft.getInstance().font;
    private GuiGraphics g;
    private double since = -100;
    private float rate = 300, front, tipX, tipY;
    private int count, total = 400, chimed;
    private boolean quick, finished, inside;
    /** Letters that came loose, of whichever leaf was turned last: x, y and code point of each. */
    private static float[] flying = new float[0];
    private static int flyers, way;
    private static double flew = -100;
    /** The letters are not being drawn but picked up. */
    private boolean picking;

    // ---- writing

    /** Begins a leaf, after that many seconds. What was read before is written faster. */
    void start(boolean before, float wait) {
        since = Light.time() + wait;
        quick = before;
        finished = false;
        chimed = 0;
        total = 400;
    }

    void finish() {
        finished = true;
    }

    boolean finished() {
        return finished;
    }

    void begin(GuiGraphics g) {
        this.g = g;
        count = 0;
        inside = false;
        rate = quick ? Math.max(900, total / 0.35f) : Math.max(210, total / 2.6f);
        front = finished ? Float.MAX_VALUE : (float) (Light.time() - since) * rate;
    }

    /** The light at the tip, and the sound of it. */
    void end() {
        total = Math.max(40, count);
        if (finished) return;
        if (front > count + DRY * rate) finished = true;
        if (!inside || front > count) return;
        double t = Light.time();
        mark(g, tipX, tipY + 3, 11 + 2 * Mth.sin((float) t * 20), 0, Light.DOT, Light.fade(EMBER, 0.55f));
        mark(g, tipX, tipY + 3, 4, (float) t * 5, Light.GEM, Light.fade(0xFFF3D0, 0.95f));
        if (Config.EFFECTS.get() > 0) for (int i = 0; i < 7; i++) {
            float k = (float) ((t * 1.9 + i / 7.0) % 1);
            mark(g, tipX - k * 16 + 3 * Mth.sin(i * 9), tipY + 3 + (i % 3 - 1) * 9 * k - 6 * k * (1 - k), 1.8f * (1 - k), i, Light.GEM, Light.fade(AMBER, 1 - k));
        }
        flush(g);
        if (!quick && front > chimed) {
            chimed = (int) front + 26;
            Paper.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f + (float) Math.random() * 0.7f, 0.16f);
        }
    }

    /** How much there is, from 0 to 1, of something that is not writing and takes the time of that many letters. */
    float thing(int letters) {
        if (picking) return 0;
        float k = finished ? 1 : Mth.clamp((front - count) / (letters + 0.25f * rate), 0, 1);
        count += letters;
        return k * k * (3 - 2 * k);
    }

    void text(FormattedCharSequence line, float x, float y, int color) {
        if (finished && !picking) {
            font.drawInBatch(line, x, y, color, false, g.pose().last().pose(), g.bufferSource(), Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            return;
        }
        float[] at = {x};
        line.accept((i, style, code) -> {
            // Without its colour, which would win over the light it is made of at first.
            var one = FormattedCharSequence.codepoint(code, style.getColor() == null ? style : style.withColor((TextColor) null));
            float wide = font.getSplitter().stringWidth(one);
            if (picking) pick(at[0], y, code);
            else {
                float age = (front - count++) / rate;
                if (age > 0 && code != ' ') letter(one, code, wide, at[0], y, age, style.getColor() == null ? color : 0xFF000000 | style.getColor().getValue());
            }
            at[0] += wide;
            return true;
        });
    }

    void text(String s, float x, float y, int color) {
        text(FormattedCharSequence.forward(s, Style.EMPTY), x, y, color);
    }

    private void letter(FormattedCharSequence one, int code, float wide, float x, float y, float age, int color) {
        if (age * rate < 1.5f) {
            tipX = x + wide;
            tipY = y;
            inside = true;
        }
        if (Config.STEADY_LIGHT.get()) {
            put(one, x, y, Light.fade(color, Math.max(0.05f, Math.min(1, age / DRY))));
        } else if (age < RUNE && !quick) {
            float k = age / RUNE;
            put(rune(code * 31 + (int) (x * 7) + (int) (age / 0.09f)), x + (wide - 5) / 2, y - 2.5f * (1 - k) * (1 - k), Light.fade(Light.mix(EMBER, AMBER, k), 0.35f + 0.65f * k));
        } else {
            float k = Mth.clamp((age - RUNE) / (DRY - RUNE), 0, 1);
            put(one, x, y, 0xFF000000 | Light.mix(AMBER, color, k));
        }
    }

    private static FormattedCharSequence rune(int seed) {
        return FormattedCharSequence.codepoint('a' + Math.floorMod(seed * 0x9E3779B1 >>> 7, 26), Style.EMPTY.withFont(RUNES));
    }

    private void put(FormattedCharSequence s, float x, float y, int argb) {
        put(g, s, x, y, argb);
    }

    private static void put(GuiGraphics g, FormattedCharSequence s, float x, float y, int argb) {
        if (argb >>> 24 < 8) return;
        Minecraft.getInstance().font.drawInBatch(s, x, y, argb, false, g.pose().last().pose(), g.bufferSource(), Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    // ---- letting go

    /** Remembers where every letter is; {@code all} goes over them once more. */
    void loose(int by, Runnable all) {
        picking = true;
        flyers = 0;
        all.run();
        picking = false;
        flew = Light.time();
        way = by;
    }

    boolean picking() {
        return picking;
    }

    private void pick(float x, float y, int code) {
        if (code == ' ' || flyers >= 700) return;
        if (flyers * 3 + 3 > flying.length) flying = java.util.Arrays.copyOf(flying, Math.max(600, flying.length * 2));
        flying[flyers * 3] = x;
        flying[flyers * 3 + 1] = y;
        flying[flyers++ * 3 + 2] = code;
    }

    /** The letters on their way out, over everything else. {@code left} is where the open book begins, for the light that sweeps over it. */
    static void fly(GuiGraphics g, int left) {
        float age = (float) (Light.time() - flew);
        if (age > 1.1f || age < 0 || flyers == 0) return;
        int keep = Config.STEADY_LIGHT.get() || Config.EFFECTS.get() == 0 ? 0 : Mth.clamp(100 / Math.max(1, Config.EFFECTS.get()) + flyers / 260, 1, 8);
        if (keep == 0) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 260);
        for (int i = 0; i < flyers; i++) {
            float x = flying[i * 3], y = flying[i * 3 + 1], far = (x - left) / Paper.WIDTH, wait = (way > 0 ? 1 - far : far) * 0.34f, t = (age - wait) / 0.62f;
            if (t >= 1) continue;
            if (t <= 0) {
                put(g, FormattedCharSequence.codepoint((int) flying[i * 3 + 2], Style.EMPTY), x, y, 0xFF000000 | Reading.INK);
                continue;
            }
            if (i % keep != 0) continue;
            float e = t * t, spin = i * 2.4f + t * 5;
            put(g, rune(i * 17 + (int) (t * 5)), x - way * 70 * e + Mth.cos(spin) * 14 * t, y - 46 * e + Mth.sin(spin) * 10 * t, Light.fade(Light.mix(AMBER, EMBER, t), (1 - t) * 0.95f));
        }
        g.flush();
        g.pose().popPose();
    }

    // ---- marks of light and ink, from the sheet of light

    private static float[] v = new float[9 * 4 * 64];
    private static int n;
    private static final Vector3f P = new Vector3f();

    /** Laid over the paper rather than added to it: on something this pale, added light cannot be seen. */
    static void mark(GuiGraphics g, float x, float y, float half, float roll, int cell, int argb) {
        mark(g, x, y, half, half, roll, cell, argb);
    }

    static void mark(GuiGraphics g, float x, float y, float halfX, float halfY, float roll, int cell, int argb) {
        if (argb >>> 24 == 0 || halfX <= 0) return;
        if (n + 36 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
        float s = Mth.sin(roll), c = Mth.cos(roll), u0 = Light.u(cell) + 0.002f, v0 = Light.v(cell) + 0.002f;
        var m = g.pose().last().pose();
        for (int i = 0; i < 4; i++) { // counter-clockwise, as the game draws its screens
            float a = i == 0 || i == 1 ? -1 : 1, b = i == 0 || i == 3 ? -1 : 1;
            m.transformPosition(P.set(x + (a * c - b * s) * halfX, y + (a * s + b * c) * halfY, 0));
            v[n++] = P.x;
            v[n++] = P.y;
            v[n++] = P.z;
            v[n++] = a < 0 ? u0 : u0 + 0.121f;
            v[n++] = b < 0 ? v0 : v0 + 0.121f;
            v[n++] = (argb >> 16 & 255) / 255f;
            v[n++] = (argb >> 8 & 255) / 255f;
            v[n++] = (argb & 255) / 255f;
            v[n++] = (argb >>> 24) / 255f;
        }
    }

    /** One flat piece of light in the round, corners in order, where the pose of the screen is now. */
    static void face(GuiGraphics g, int cell, int argb, float... at) {
        if (n + 36 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
        float u0 = Light.u(cell) + 0.002f, v0 = Light.v(cell) + 0.002f;
        var m = g.pose().last().pose();
        for (int i = 0; i < 4; i++) {
            m.transformPosition(P.set(at[i * 3], at[i * 3 + 1], at[i * 3 + 2]));
            v[n++] = P.x;
            v[n++] = P.y;
            v[n++] = P.z;
            v[n++] = i == 0 || i == 3 ? u0 : u0 + 0.121f;
            v[n++] = i < 2 ? v0 : v0 + 0.121f;
            v[n++] = (argb >> 16 & 255) / 255f;
            v[n++] = (argb >> 8 & 255) / 255f;
            v[n++] = (argb & 255) / 255f;
            v[n++] = (argb >>> 24) / 255f;
        }
    }

    /** The three sides of a box that a lesson shows: the top, and the ones to the right and to the front. */
    static void box(GuiGraphics g, int cell, int argb, float x0, float y0, float z0, float x1, float y1, float z1) {
        face(g, cell, argb, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        face(g, cell, argb, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1);
        face(g, cell, argb, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1);
    }

    static void flush(GuiGraphics g) {
        g.flush();
        if (n == 0) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, Light.SHEET);
        Late.upload(v, n, 1);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        n = 0;
    }
}
