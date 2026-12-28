package telurica.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import telurica.Config;
import telurica.Telurica;
import telurica.book.BookData;
import telurica.book.Page;
import telurica.core.Job;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The page bar in the place of the hotbar, the bill beside it, and what the book has to say. */
final class Hud {
    static final ResourceLocation TEX = Telurica.id("textures/gui/hud.png");
    private static final int STEP = 21, PANEL = 0xC0201512, EDGE = 0xFF7D3A22;
    private static int namedPage = -1, namedSize = -1;
    private static double namedAt;
    @Nullable private static Page hinted;
    private static double hintedAt;

    private Hud() {}

    static String number(long n) {
        if (n >= 10_000_000) return String.format(Locale.ROOT, "%.0fM", n / 1e6);
        if (n >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", n / 1e6);
        if (n >= 100_000) return String.format(Locale.ROOT, "%.0fk", n / 1e3);
        return n >= 10_000 ? String.format(Locale.ROOT, "%.1fk", n / 1e3) : String.format(Locale.ROOT, "%d", n);
    }

    /** Whether our bar takes the place of the game's. */
    static boolean instead() {
        return ClientBook.shown > 0.01f || ClientBook.shownBefore > 0.01f;
    }

    static void draw(GuiGraphics g, float partial, int w, int h) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        float shown = Mth.lerp(partial, ClientBook.shownBefore, ClientBook.shown);
        if (shown > 0.01f && ClientBook.book != null) {
            RenderSystem.enableBlend();
            bar(g, mc, shown, w, h);
            if (shown > 0.6f) {
                name(g, mc.font, w, h);
                pointer(g, mc, w, h);
                bill(g, mc.font, w, h);
                if (Config.HINTS.get()) hints(g, mc.font, w, h);
            }
        }
        said(g, mc.font, w, h);
        RenderSystem.disableBlend();
    }

    // ---- the bar

    private static void bar(GuiGraphics g, Minecraft mc, float shown, int w, int h) {
        int x0 = w / 2 - (STEP * 9 + 12) / 2, y = h - 22 + (int) ((1 - shown) * 26);
        g.blit(TEX, x0, y, 50, 0, 6, 22, 128, 64);
        g.blit(TEX, x0 + 6 + STEP * 9, y, 58, 0, 6, 22, 128, 64);
        for (int i = 0; i < BookData.BAR; i++) {
            // The pages open one after the other, from the middle.
            float k = Mth.clamp(shown * 2.2f - Math.abs(i - 4) * 0.28f, 0, 1);
            if (k <= 0) continue;
            boolean on = i == ClientBook.book.page();
            int x = x0 + 6 + i * STEP, py = y - (on ? 3 : 0) + (int) ((1 - k) * 12);
            g.blit(TEX, x, py, on ? 24 : 0, 0, 22, 22, 128, 64);
            var s = ClientBook.stackOf(i);
            if (!s.isEmpty()) g.renderItem(s, x + 3, py + 3);
            else g.drawString(mc.font, String.valueOf(i + 1), x + 11 - mc.font.width(String.valueOf(i + 1)) / 2, py + 7, 0x9A7A5232, false);
        }
    }

    private static void name(GuiGraphics g, Font f, int w, int h) {
        var b = ClientBook.book;
        var p = ClientBook.page();
        int size = p == null || p.max == 0 ? -1 : Gesture.size(p);
        if (namedPage != b.page() || namedSize != size) {
            namedPage = b.page();
            namedSize = size;
            namedAt = ClientBook.seconds;
        }
        double t = ClientBook.seconds - namedAt;
        boolean empty = b.pages().stream().allMatch(ItemStack::isEmpty);
        if (empty) {
            center(g, f, Component.translatable("telurica.hud.no_pages", key(Keys.BOOK)), w / 2, h - 58, 0xFFF0C0, 1);
            return;
        }
        if (t > 2.4) return;
        float a = (float) Math.min(1, (2.4 - t) * 2);
        var c = p == null ? Component.translatable("telurica.hud.empty_page").withStyle(ChatFormatting.GRAY) : ClientBook.stackOf(b.page()).getHoverName().copy();
        if (p != null) {
            if (p == Page.SLOPE || p == Page.RIVER) c.append(" · ").append(Component.translatable("telurica.width", size * 2 + 1));
            else if (size >= 0 && p != Page.PLATE) c.append(" · ").append(Component.translatable("telurica.size", size * 2 + 1));
        }
        center(g, f, c, w / 2, h - 58, 0xFFE6A0, a);
    }

    // ---- next to the crosshair: what is being measured

    private static void pointer(GuiGraphics g, Minecraft mc, int w, int h) {
        var p = ClientBook.page();
        if (p == null) return;
        Component c = null;
        var aim = Gesture.aim;
        if (p == Page.STAKE) {
            var b = Gesture.box != null ? Gesture.box : ClientBook.selection();
            if (b != null) c = Component.translatable("telurica.hud.area", b.getXSpan(), b.getZSpan(), b.getYSpan());
        } else if (p.pulls() && Gesture.dragging()) c = Component.translatable("telurica.hud.pull", (p == Page.WELL ? "-" : "+") + Gesture.amount());
        else if (p == Page.PLUMB && aim != null) {
            int d = aim.getBlockPos().getY() - Gesture.zero;
            c = Component.translatable("telurica.hud.height", (d > 0 ? "+" : "") + d).append(Component.literal("  y " + aim.getBlockPos().getY()).withStyle(ChatFormatting.GRAY));
        } else if ((p == Page.SLOPE || p == Page.RIVER) && Gesture.dragging() && Gesture.start() != null && aim != null) {
            var d = aim.getBlockPos().subtract(Gesture.start());
            c = Component.literal((int) Math.round(Math.hypot(d.getX(), d.getZ())) + (d.getY() == 0 ? "" : "  " + (d.getY() > 0 ? "+" : "") + d.getY()));
            if (p == Page.RIVER) c = c.copy().append(Component.literal("  ")).append(Component.translatable("telurica.hud.depth", Gesture.amount()));
        } else if (p == Page.RIVER) c = Component.translatable(Gesture.dry ? "telurica.mode.river.dry" : "telurica.mode.river.water");
        else if (p == Page.PLATE && !ClientBook.plan.isEmpty()) {
            var s = ClientBook.planSize;
            var m = Component.translatable("telurica.hud.area", s.getX(), s.getZ(), s.getY());
            if (Gesture.turn > 0) m.append(" · ").append(Component.translatable("telurica.mode.turn", Gesture.turn * 90));
            if (Gesture.mirror) m.append(" · ").append(Component.translatable("telurica.mode.mirror"));
            c = m;
        } else if (p == Page.PLAIN && aim != null) c = Component.literal("y " + aim.getBlockPos().getY());
        if (c != null) center(g, mc.font, c, w / 2, h / 2 + 12, 0xFFF0C0, 0.95f);
        if (p == Page.MOSS && ClientBook.book != null) {
            var pal = ClientBook.book.palette();
            for (int i = 0; i < pal.size(); i++) g.renderItem(new ItemStack(pal.get(i).getBlock()), w / 2 - pal.size() * 9 + i * 18, h / 2 + 24);
        }
    }

    // ---- the bill

    private static void bill(GuiGraphics g, Font f, int w, int h) {
        var b = ClientBook.bills;
        billTop = h * 11 / 20;
        if (b == null || b.slot() < 0 && b.jobTotal() == 0) return;
        int pw = 108, x = w - pw - 6;
        if (b.jobTotal() > 0) {
            float k = (float) b.jobDone() / b.jobTotal();
            int y = billTop = h * 11 / 20 - 38;
            panel(g, x, y, pw, 38);
            var halt = Component.translatable("telurica.hud.stop", key(Keys.EXECUTE));
            g.drawString(f, halt, x + pw - 6 - f.width(halt), y + 26, 0xFFC94A, false);
            var st = Job.Status.values()[Mth.clamp(b.jobStatus(), 0, Job.Status.values().length - 1)];
            g.drawString(f, st == Job.Status.WORKING ? Component.translatable("telurica.hud.working", (int) (k * 100)) : Component.translatable("telurica.status." + st.name().toLowerCase(Locale.ROOT)), x + 6, y + 6, st == Job.Status.WORKING ? 0xFFE6A0 : 0xFF9A80, false);
            meter(g, x + 6, y + 18, pw - 12, k, 0xFFFFC94A);
            g.drawString(f, number(b.jobDone()) + " / " + number(b.jobTotal()), x + 6, y + 26, 0xCDB688, false);
            return;
        }
        var missing = b.lines().stream().filter(l -> l.missing() > 0).toList();
        int rows = Math.min(5, missing.size());
        var go = Component.translatable("telurica.hud.execute", key(Keys.EXECUTE));
        var drop = Component.translatable("telurica.hud.clear", key(Keys.CLEAR));
        boolean oneRow = f.width(go) + f.width(drop) + 18 <= pw;
        int ph = 50 + (b.moves() > 0 ? 10 : 0) + (rows == 0 ? 10 : rows * 17 + (missing.size() > rows ? 9 : 0)) + (oneRow ? 14 : 24), y = Math.max(4, h * 11 / 20 - ph);
        billTop = y;
        panel(g, x, y, pw, ph);
        g.drawString(f, go, x + 6, y + ph - (oneRow ? 12 : 22), 0xFFC94A, false);
        g.drawString(f, drop, oneRow ? x + pw - 6 - f.width(drop) : x + 6, y + ph - 12, 0xB89A5A, false);
        int cy = y + 6;
        square(g, x + 6, cy, 0xFFFF4B3A);
        g.drawString(f, Component.translatable("telurica.bill.cuts", number(b.cuts())), x + 16, cy, 0xEFE0BD, false);
        cy += 11;
        square(g, x + 6, cy, 0xFF6FC3FF);
        g.drawString(f, Component.translatable("telurica.bill.fills", number(b.fills())), x + 16, cy, 0xEFE0BD, false);
        cy += 11;
        if (b.moves() > 0) {
            square(g, x + 6, cy, 0xFFB893DC);
            g.drawString(f, Component.translatable("telurica.bill.moves", number(b.moves())), x + 16, cy, 0xEFE0BD, false);
            cy += 10;
        }
        boolean poor = b.power() < b.energy();
        meter(g, x + 6, cy + 1, pw - 12, b.energy() == 0 ? 1 : (float) Math.min(1, (double) b.power() / b.energy()), poor ? 0xFFFF6A4A : 0xFFFFC94A);
        g.drawString(f, number(b.energy()) + " FE", x + 6, cy + 8, poor ? 0xFF9A80 : 0xCDB688, false);
        var have = number(b.power());
        g.drawString(f, have, x + pw - 6 - f.width(have), cy + 8, poor ? 0xFF9A80 : 0x9A8A6A, false);
        cy += 19;
        if (rows == 0) {
            g.drawString(f, Component.translatable("telurica.bill.ok"), x + 6, cy, 0x9BE07A, false);
            return;
        }
        for (int i = 0; i < rows; i++) {
            var l = missing.get(i);
            item(g, l.item(), x + 5, cy);
            g.drawString(f, Component.translatable("telurica.bill.missing", number(l.missing())), x + 25, cy + 4, l.craftable() ? 0xFFE6A0 : 0xFF9A80, false);
            cy += 17;
        }
        if (missing.size() > rows) g.drawString(f, "+" + (missing.size() - rows), x + 6, cy, 0xCDB688, false);
    }

    /** Any earth or stone will do for what ends up buried: both are shown, or it would look like a second line of dirt. */
    static void item(GuiGraphics g, ItemStack s, int x, int y) {
        if (!s.isEmpty()) {
            g.renderItem(s, x, y);
            return;
        }
        for (int i = 0; i < 2; i++) {
            g.pose().pushPose();
            g.pose().translate(x + i * 6, y + i * 6, i * 20);
            g.pose().scale(0.65f, 0.65f, 1);
            g.renderItem(new ItemStack(i == 0 ? Items.DIRT : Items.COBBLESTONE), 0, 0);
            g.pose().popPose();
        }
    }

    private static void square(GuiGraphics g, int x, int y, int argb) {
        g.fill(x, y, x + 7, y + 7, argb);
        g.fill(x + 1, y + 1, x + 6, y + 6, argb & 0xFFFFFF | 0x90000000);
    }

    static void meter(GuiGraphics g, int x, int y, int w, float k, int argb) {
        g.fill(x, y, x + w, y + 4, 0xFF120A08);
        g.fill(x + 1, y + 1, x + 1 + (int) ((w - 2) * Mth.clamp(k, 0, 1)), y + 3, argb);
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, PANEL);
        g.fill(x, y + 1, x + 1, y + h - 1, PANEL);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, PANEL);
        g.fill(x + 2, y, x + w - 2, y + 1, EDGE);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, EDGE);
    }

    // ---- what the buttons do

    private static String key(KeyMapping k) {
        return k.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
    }

    /** Xaero's minimap lives in the upper left corner: the hints go to the other side, above the bill. */
    private static final boolean MINIMAP = net.minecraftforge.fml.ModList.get().isLoaded("xaerominimap") || net.minecraftforge.fml.ModList.get().isLoaded("xaerominimapfair");
    private static int billTop;

    /** What this page does, beside the view and away from the chat and the book. It leaves once it had time to be read. */
    private static void hints(GuiGraphics g, Font f, int w, int h) {
        var p = ClientBook.page();
        double t = ClientBook.seconds - hintedAt;
        if (p != hinted) {
            hinted = p;
            hintedAt = ClientBook.seconds;
            return;
        }
        float a = (float) Math.min(1, Math.min(t * 5, (14 - t) * 1.5));
        if (p == null || a < 0.05f) return;
        int room = Math.min(170, w / 4);
        var rows = new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (var part : Component.translatable("telurica.hint." + p.name().toLowerCase(Locale.ROOT)).getString().split("  +")) rows.addAll(f.split(Component.literal(part), room));
        if (p == Page.RIVER || p == Page.PLATE) rows.addAll(f.split(Component.translatable("telurica.hud.mode", key(Keys.MODE)), room));
        rows.addAll(f.split(Component.translatable("telurica.hud.undo", key(Keys.UNDO)).append("  ").append(Component.translatable("telurica.hud.close", key(Keys.BOOK))), room));
        int wide = rows.stream().mapToInt(f::width).max().orElse(0), y = h * 2 / 5 - rows.size() * 10, o = (int) (a * 255) << 24;
        int x = MINIMAP ? w - wide - 18 : 4;
        if (MINIMAP && (y = billTop - 6 - rows.size() * 10) < 18) return; // a long bill has more to say
        g.fill(x, y - 16, x + wide + 10, y + rows.size() * 10 + 2, (int) (a * 0x70) << 24 | 0x140C0A);
        g.fill(x, y - 16, x + 1, y + rows.size() * 10 + 2, o | 0xFFC94A);
        g.drawString(f, ClientBook.stackOf(ClientBook.book.page()).getHoverName(), x + 5, y - 12, o | 0xFFE6A0, true);
        for (var r : rows) {
            g.drawString(f, r, x + 5, y, o | 0xE6D8B4, true);
            y += 10;
        }
    }

    // ---- words

    private static void said(GuiGraphics g, Font f, int w, int h) {
        int y = h - 86; // above the line where the game and other mods write their own notices
        List<ClientBook.Said> l = ClientBook.said;
        for (int i = l.size() - 1; i >= 0; i--) {
            var s = l.get(i);
            double t = ClientBook.seconds - s.at();
            float a = (float) Math.min(1, Math.min(t * 6, (4 - t) * 2));
            if (a <= 0.03f) continue;
            int rgb = switch (s.tone()) {
                case GOOD -> 0xFFE6A0;
                case BAD -> 0xFF8A70;
                case PLAIN -> 0xEFE0BD;
            };
            center(g, f, s.text(), w / 2, y, rgb, a);
            y -= 13;
        }
    }

    private static void center(GuiGraphics g, Font f, @Nullable Component c, int x, int y, int rgb, float a) {
        if (c == null || a < 0.04f) return;
        int tw = f.width(c), o = (int) (a * 255) << 24;
        g.fill(x - tw / 2 - 4, y - 2, x + tw / 2 + 4, y + 10, (int) (a * 110) << 24 | 0x140C0A);
        g.drawString(f, c, x - tw / 2, y, o | rgb, true);
    }
}
