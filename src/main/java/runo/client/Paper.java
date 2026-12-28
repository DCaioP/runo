package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import runo.Runo;
import runo.registry.ModRegistry;

/** What the screens of the two books have in common: the open book, its bookmarks, and a leaf on its way from one side to the other. */
final class Paper {
    static final net.minecraft.resources.ResourceLocation TEX = Runo.id("textures/gui/grimoire.png");
    static final int SHEET = 512, WIDTH = 288, TALL = Reading.TALL, LOW = 148, STEP = 24;
    private static final int TURN = 8;
    private int turned = TURN;
    private boolean back;

    void turn(boolean backwards) {
        turned = 0;
        back = backwards;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModRegistry.SOUND_PAGE.get(), 0.95f + (float) Math.random() * 0.15f, 0.6f));
    }

    void tick() {
        turned++;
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

    void sheet(GuiGraphics g, int left, int top, float partial, int high) {
        float t = (turned + partial) / TURN;
        if (t >= 1) return;
        t = t * t * (3 - 2 * t);
        if (back) t = 1 - t;
        float k = Mth.cos(t * Mth.PI); // 1 on the right, -1 on the left
        int mid = left + WIDTH / 2, v = high == TALL ? 150 : 0;
        g.pose().pushPose();
        g.pose().translate(mid, top + 6 - Mth.sin(t * Mth.PI) * 5, 200);
        g.pose().scale(Math.max(0.01f, Math.abs(k)), 1, 1);
        float shade = 0.75f + 0.25f * Math.abs(k);
        g.setColor(shade, shade, shade, 1);
        if (k > 0) g.blit(TEX, 0, 0, WIDTH / 2f, v + 6, 138, high - 12, SHEET, SHEET);
        else g.blit(TEX, -138, 0, 6, v + 6, 138, high - 12, SHEET, SHEET);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }
}
