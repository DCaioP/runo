package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A small question mark beside a title, which opens the guide where that is explained.
 *
 * @param x,y where the title begins, on the screen
 * @param w how wide all that answers to a click is; the mark is at its end
 * @param place the paragraph it leads to, by the name of its text
 */
record Seal(int x, int y, int w, String place) {
    /** Room it takes after a title. */
    static final int ROOM = 14;

    /** Beside a title, which leads there as well. */
    static Seal title(int x, int y, Component title, String place) {
        return new Seal(x, y, Minecraft.getInstance().font.width(title) + ROOM, "runo.guide." + place);
    }

    /** By itself, after something that already does something else when clicked. */
    static Seal after(int x, int y, Component words, String place) {
        return new Seal(x + Minecraft.getInstance().font.width(words) + 2, y, ROOM - 2, "runo.guide." + place);
    }

    boolean over(double mx, double my) {
        return mx >= x - 1 && mx < x + w && my >= y - 2 && my < y + 10;
    }

    void draw(GuiGraphics g, int ink, int light, int mx, int my) {
        boolean over = over(mx, my);
        float cx = x + w - 5.5f, cy = y + 3.5f;
        if (over) Pen.mark(g, cx, cy, 9, 0, Light.DOT, Light.fade(Pen.EMBER, 0.55f + 0.25f * Light.pulse(5, 0)));
        Pen.mark(g, cx, cy, over ? 7 : 6, 0, Light.RING, Light.fade(light, over ? 1 : 0.75f));
        Pen.flush(g);
        g.drawString(Minecraft.getInstance().font, "?", (int) (cx - 2), y, ink, false);
    }

    /** Which chapter it opens. */
    FormattedCharSequence says() {
        return Component.translatable("runo.screen.tab.guide").append(" › ").append(Component.translatable(place.substring(0, place.lastIndexOf('.')))).withStyle(net.minecraft.ChatFormatting.GOLD).getVisualOrderText();
    }
}
