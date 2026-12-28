package runo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.Runo;
import runo.registry.ModRegistry;

/** What the screens of the two books have in common: the open book, its bookmarks, and the leaf of light that passes when a page changes. */
final class Paper {
    static final net.minecraft.resources.ResourceLocation TEX = Runo.id("textures/gui/grimoire.png");
    static final int SHEET = 512, WIDTH = 288, TALL = Reading.TALL, LOW = 148, STEP = 24;
    /** Seconds a leaf takes to pass. */
    private static final float PASS = 0.62f;
    private double turned = -10;
    private boolean back;

    void turn(boolean backwards) {
        turned = Light.time();
        back = backwards;
        play(ModRegistry.SOUND_PAGE.get(), 0.95f + (float) Math.random() * 0.15f, 0.6f);
        play(SoundEvents.AMETHYST_BLOCK_RESONATE, backwards ? 1.1f : 1.4f, 0.35f);
    }

    static void play(SoundEvent s, float pitch, float volume) {
        if (Config.SOUNDS.get()) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    static void book(GuiGraphics g, int left, int top, boolean low) {
        g.blit(TEX, left, top, 0, low ? 0 : 150, WIDTH, low ? LOW : TALL, SHEET, SHEET);
    }

    /** One bookmark; without an icon, it is the one of the languages. */
    static void mark(GuiGraphics g, Screen screen, int left, int top, int n, boolean on, @Nullable ItemStack icon, Component name, int mx, int my) {
        int x = left - (on ? 21 : 17), y = top + 10 + n * STEP;
        g.blit(TEX, x, y, on ? 328 : 300, 112, 24, 20, SHEET, SHEET);
        if (icon != null) g.renderItem(icon, x + 5, y + 2);
        else g.blit(TEX, x + 5, y + 2, 430, 112, 16, 16, SHEET, SHEET);
        if (over(left, top, n, mx, my)) screen.setTooltipForNextRenderPass(java.util.List.of(name.getVisualOrderText()));
    }

    static boolean over(int left, int top, int n, double mx, double my) {
        int y = top + 10 + n * STEP;
        return mx >= left - 21 && mx < left && my >= y && my < y + 20;
    }

    /** A leaf made of light goes from one side to the other, with runes on it and sparks behind its edge. */
    void sheet(GuiGraphics g, int left, int top, int high) {
        Pen.fly(g, left);
        float t = (float) (Light.time() - turned) / PASS;
        if (t < 0 || t >= 1) return;
        float shown = Mth.sin(t * Mth.PI);
        t = t * t * (3 - 2 * t);
        if (back) t = 1 - t;
        float k = Mth.cos(t * Mth.PI), wide = 138 * k; // to the right of the spine at first, to the left at the end
        int mid = left + WIDTH / 2, v = high == TALL ? 150 : 0, y = top + 6, tall = high - 12;
        float lift = Mth.sin(t * Mth.PI) * 7, edge = mid + wide;
        g.pose().pushPose();
        g.pose().translate(0, -lift, 240);
        g.pose().pushPose();
        g.pose().translate(mid, y, 0);
        g.pose().scale(Math.max(0.01f, Math.abs(k)), 1, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1, 0.86f, 0.52f, 0.62f * shown + 0.12f);
        if (k > 0) g.blit(TEX, 0, 0, WIDTH / 2f, v + 6, 138, tall, SHEET, SHEET);
        else g.blit(TEX, -138, 0, 6, v + 6, 138, tall, SHEET, SHEET);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
        if (!Config.STEADY_LIGHT.get()) {
            for (int i = 0; i < 12; i++) { // the twelve runes, written on it
                float x = mid + wide * (0.24f + 0.26f * (i % 3)), yy = y + tall * (0.15f + 0.235f * (i / 3));
                Pen.mark(g, x, yy, 13 * Math.abs(k), 13, 0, Light.GLYPH + i, Light.fade(Pen.AMBER, 0.85f * shown));
            }
            for (int i = 0; i < 9; i++) Pen.mark(g, edge, y + tall * (i + 0.5f) / 9, 9, tall / 13f, 0, Light.DOT, Light.fade(Pen.EMBER, 0.5f * shown));
            int sparks = 26 * Config.EFFECTS.get() / 100;
            for (int i = 0; i < sparks; i++) {
                float q = Mth.frac(i * 0.618f + t * 0.7f), trail = (back ? -1 : 1) * q * (18 + i % 5 * 9);
                Pen.mark(g, edge + trail, y + tall * Mth.frac(i * 0.381f) + 12 * q * Mth.sin(i * 5), 2.6f * (1 - q), i + t * 4, Light.GEM, Light.fade(i % 3 == 0 ? 0xFFF3D0 : Pen.EMBER, (1 - q) * shown));
            }
        }
        g.flush();
        g.fill((int) edge - 1, y, (int) edge + 1, y + tall, Light.fade(0xFFE9B0, 0.9f * shown));
        Pen.flush(g);
        g.pose().popPose();
    }
}
