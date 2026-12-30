package runo.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import runo.book.Page;

import java.util.List;

/**
 * At the foot of the leaf where the blocks are changed, for as long as the rune of the trail is in the hand: all the ways that the trail can be made, each a small model and one click
 * away, and the door to where they are painted.
 */
final class Shelf {
    /** How much of the leaf it takes, and where in it the models and the door are. */
    static final int HIGH = 62, CARDS = 13, STEP = 19, IN_ROW = 6, ROWS = 2, DOOR = CARDS + ROWS * STEP + 2;
    private static final int X = Reading.RIGHT, WIDE = Reading.WIDE;

    final Molds molds = new Molds();
    private int from;
    /** When it was first seen, and when one was taken last. */
    private double seen = -1, taken = -10;

    /** Whether the rune of the trail is what is being used. */
    static boolean there() {
        return ClientBook.rune() == Page.TRAIL;
    }

    /** Below that it begins. */
    static int top() {
        return Paper.TALL - 14 - HIGH + 2;
    }

    private Component title() {
        var m = molds.mold();
        return Component.translatable("runo.screen.molds.now", m == null ? Molds.plain() : Molds.called(m));
    }

    Seal help(BookScreen on) {
        return new Seal(on.getGuiLeft() + X, on.getGuiTop() + top(), Math.min(WIDE, Minecraft.getInstance().font.width(title()) + Seal.ROOM), "runo.guide.molds.0");
    }

    void draw(BookScreen on, GuiGraphics g, int mx, int my) {
        var all = molds.cards();
        if (seen < 0) {
            seen = Light.time();
            for (int i = 0; i < all.size(); i++) if (molds.is(all.get(i))) from = i / IN_ROW - ROWS + 1;
        }
        int x0 = on.getGuiLeft() + X, y0 = on.getGuiTop() + top();
        float fresh = Mth.clamp(1 - (float) (Light.time() - taken) / 0.9f, 0, 1);
        Hud.fit(g, Minecraft.getInstance().font, title(), x0, y0, WIDE - Seal.ROOM, 1, 0xFF000000 | Light.mix(Reading.RUST, Pen.EMBER, fresh));
        g.fill(x0, y0 + 10, x0 + WIDE, y0 + 11, 0x508E2A22);
        int rows = (all.size() + IN_ROW - 1) / IN_ROW;
        from = Mth.clamp(from, 0, Math.max(0, rows - ROWS));
        int under = at(on, mx, my);
        for (int i = from * IN_ROW; i < Math.min(all.size(), (from + ROWS) * IN_ROW); i++) {
            var c = all.get(i);
            int n = i - from * IN_ROW, x = x0 + n % IN_ROW * STEP, y = y0 + CARDS + n / IN_ROW * STEP;
            boolean is = molds.is(c), over = under == i;
            Choosing.panel(g, x, y, x + STEP - 1, y + STEP - 1, is ? 0xFFB5661A : over ? 0xA0B5661A : 0x40704A2C, is ? 0xFFF6E2A8 : 0x60FFF3C4);
            float k = Mth.clamp((float) (Light.time() - seen) * 5 - n * 0.22f, 0, 1), hop = is ? Mth.sin(fresh * Mth.PI) : 0; // they come up one after the other
            k = 1 - (1 - k) * (1 - k);
            float cx = x + (STEP - 1) / 2f, cy = y + (STEP - 1) / 2f;
            if (is && fresh > 0) {
                Pen.mark(g, cx, cy, 7 + 13 * (1 - fresh), 0, Light.RING, Light.fade(Pen.EMBER, 0.8f * fresh));
                Pen.flush(g);
            }
            if (k <= 0.05f) continue;
            g.pose().pushPose();
            g.pose().translate(cx, cy + 5 * (1 - k) - 2.5f * hop, 0);
            g.pose().scale(k + 0.22f * hop, k + 0.22f * hop, 1);
            MoldScreen.small(g, c.mold(), 0, 0, STEP - 2, over ? (float) (Light.time() * 40 % 360) : is ? 12 * Mth.sin((float) (Light.time() % 1000) * 1.1f) : 0);
            g.pose().popPose();
            if (!over) continue;
            var name = c.name().copy();
            on.tip(is ? List.of(name) : List.of(name, Component.translatable("runo.screen.molds.next").withStyle(ChatFormatting.GRAY)));
        }
        if (rows > ROWS) { // how far down it is
            int high = ROWS * STEP - 1, bar = high * ROWS / rows, at = (high - bar) * from / (rows - ROWS), x = x0 + IN_ROW * STEP;
            g.fill(x, y0 + CARDS, x + 2, y0 + CARDS + high, 0x308E2A22);
            g.fill(x, y0 + CARDS + at, x + 2, y0 + CARDS + at + bar, 0xFF8E2A22);
        }
    }

    /** The number of the model under the pointer, or -1. */
    private int at(BookScreen on, double mx, double my) {
        int c = Mth.floor((mx - on.getGuiLeft() - X) / STEP), r = Mth.floor((my - on.getGuiTop() - top() - CARDS) / STEP), i = (from + r) * IN_ROW + c;
        return c >= 0 && c < IN_ROW && r >= 0 && r < ROWS && i < molds.cards().size() ? i : -1;
    }

    /** Somebody asks where they are. */
    void here() {
        taken = Light.time();
    }

    /** Whether the click was for one of them. */
    boolean click(BookScreen on, double mx, double my) {
        int i = at(on, mx, my);
        if (i < 0) return false;
        var c = molds.cards().get(i);
        if (!molds.is(c)) {
            molds.take(c);
            taken = Light.time();
        }
        Chime.note(i % 9, 0.5f);
        return true;
    }

    /** The wheel over them, when there are more than are seen. */
    boolean scroll(BookScreen on, double mx, double my, int by) {
        if (molds.cards().size() <= ROWS * IN_ROW || at(on, mx, my) < 0) return false;
        from -= by;
        return true;
    }
}
