package runo.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import runo.book.BookData;
import runo.book.Page;
import runo.core.Cost;
import runo.core.Draft;
import runo.core.Job;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToServer;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/**
 * The leaf of all there is to be done: one work under the other, in the order in which the book will do them, each with what it is going to take. The one that
 * is chosen has all of it told on the leaf beside, and so do all of them together.
 */
final class Agenda {
    static final int TOP = 27, SUM = 172;
    private static final int X = Reading.LEFT, WIDE = Reading.WIDE, ROW = 24, ROWS = 6, UP = WIDE - 21, OUT = WIDE - 10;

    /** What is looked at: a work, {@link BookData#ALL} of them, or, for null, the drawing at hand. */
    @Nullable private static UUID at;
    /** What is looked at is not even that, but the rune in the hand: the blocks it works with, or the molds of the trail. */
    private static boolean tool;
    private static int scroll;

    private Agenda() {}

    /** One line of what is asked for, by one work or by all of them. {@code item} is empty for whatever is buried. */
    record Ask(ItemStack item, long need, long cut, long bag, long base, boolean craftable, long missing) {
        static Ask of(ToClient.Line l) {
            return new Ask(l.item(), l.need(), l.fromCut(), l.inBag(), l.inNetwork(), l.craftable(), l.missing());
        }

        /** Not how much there is in each place, but how much comes from it: then what all of them ask for is the sum of where it comes from and what is missing. */
        static Ask spent(ToClient.Line l) {
            long bag = Math.min(l.need() - l.fromCut(), l.inBag());
            return new Ask(l.item(), l.need(), l.fromCut(), bag, Math.min(l.need() - l.fromCut() - bag, l.inNetwork()), l.craftable(), l.missing());
        }

        /** The same thing for two works. What is only borrowed is there again for the next one. */
        Ask and(Ask o) {
            if (Cost.isBorrowed(item)) return need - missing >= o.need - o.missing ? this : o;
            return new Ask(item, need + o.need, cut + o.cut, bag + o.bag, base + o.base, craftable, missing + o.missing);
        }
    }

    /** All that is told of it. {@code seconds} is -1 where nobody knows. */
    record Sheet(int cuts, int fills, int moves, int blocked, long energy, boolean poor, int seconds, boolean undo, List<Ask> asks, List<ToClient.Out> out) {}

    private record Row(@Nullable ToClient.Task task, int draft) {}

    // ---- what is looked at

    static boolean any() {
        return !ClientBook.queue.tasks().isEmpty();
    }

    @Nullable
    static UUID at() {
        return at;
    }

    /** Whether there is a drawing at hand. */
    static boolean drawn() {
        return ClientBook.bills != null && ClientBook.bills.slot() >= 0;
    }

    /** Whether the rune in the hand has something of its own to choose. */
    static boolean owns() {
        var p = ClientBook.page();
        return p != null && (p == Page.TRAIL || Gesture.mixes(p));
    }

    static boolean tool() {
        return tool;
    }

    static void hand() {
        look(null);
        tool = true;
    }

    static void look(@Nullable UUID to) {
        tool = false;
        at = to;
        ClientBook.stores = null;
        Net.toServer(new ToServer.Task(ToServer.With.LOOK, to));
    }

    /**
     * The leaf was opened: at the drawing at hand, or else at the first work. Opened to change {@code blocks}, what the hand is busy with comes before any work: the drawing, or the rune, when it
     * has blocks or molds of its own. Only with neither is it the first work that will lack something.
     */
    static void open(boolean blocks) {
        scroll = 0;
        if (blocks && !drawn() && owns()) {
            hand();
            return;
        }
        UUID to = null;
        if (blocks && !drawn()) for (var t : ClientBook.queue.tasks()) if (t.kinds() > 0 && (to == null || t.aside() && !ClientBook.task(to).aside())) to = t.id();
        if (to == null && !drawn() && any()) to = ClientBook.queue.tasks().get(0).id();
        look(to);
    }

    /** A work that is over is no longer looked at. */
    static void keep() {
        boolean drawn = drawn();
        if (tool && owns()) return;
        if (tool || at == null ? !drawn && any() : BookData.ALL.equals(at) ? !any() : ClientBook.task(at) == null) look(drawn || !any() ? null : ClientBook.queue.tasks().get(0).id());
    }

    /** What the leaf beside has to tell, or null when there is nothing. */
    @Nullable
    static Sheet sheet() {
        var b = ClientBook.bills;
        if (b == null) return null;
        if (at == null) return b.slot() < 0 ? null : new Sheet(b.cuts(), b.fills(), b.moves(), b.blocked(), b.energy(), b.power() < b.energy(), -1, false, b.lines().stream().map(Ask::of).toList(), b.out());
        if (!BookData.ALL.equals(at)) {
            var t = ClientBook.task(at);
            return t == null ? null : new Sheet(t.cuts(), t.fills(), t.moves(), 0, t.energy(), t.tired(), t.seconds(), t.undo(), t.lines().stream().map(Ask::of).toList(), t.out());
        }
        int cuts = 0, fills = 0, moves = 0, seconds = 0;
        long energy = 0;
        var asks = new LinkedHashMap<Item, Ask>();
        var out = new LinkedHashMap<net.minecraft.world.level.block.Block, ToClient.Out>();
        for (var t : ClientBook.queue.tasks()) {
            cuts += t.cuts();
            fills += t.fills();
            moves += t.moves();
            seconds += t.seconds();
            energy += t.energy();
            for (var l : t.lines()) asks.merge(l.item().getItem(), Ask.spent(l), Ask::and);
            for (var o : t.out()) out.merge(o.of(), o, (x, y) -> new ToClient.Out(x.of(), x.many() + y.many(), x.along() + y.along()));
        }
        var all = new ArrayList<>(asks.values());
        all.sort((x, y) -> x.missing != y.missing ? Long.compare(y.missing, x.missing) : Long.compare(y.need, x.need));
        return new Sheet(cuts, fills, moves, 0, energy, energy > b.power(), seconds, false, all, List.copyOf(out.values()));
    }

    /** Whose block is changed by a click on that line: that of the work that is looked at, or of the first one that asks for it, and lacks it. */
    @Nullable
    static UUID whose(ItemStack item) {
        if (!BookData.ALL.equals(at)) return at;
        UUID first = null;
        for (var t : ClientBook.queue.tasks()) for (var l : t.lines()) if (l.item().getItem() == item.getItem()) {
            if (l.missing() > 0) return t.id();
            if (first == null) first = t.id();
        }
        return first;
    }

    /** Which work a block that was left out is let in again to: that which is looked at, or the first one that is without it. */
    @Nullable
    static UUID without(net.minecraft.world.level.block.Block of) {
        if (BookData.ALL.equals(at)) for (var t : ClientBook.queue.tasks()) if (t.out().stream().anyMatch(o -> o.of() == of)) return t.id();
        return at;
    }

    private static List<Row> rows() {
        var all = new ArrayList<Row>();
        for (var t : ClientBook.queue.tasks()) all.add(new Row(t, -1));
        for (int i = 0; i < ClientBook.drafts.length; i++) if (!ClientBook.drafts[i].map.isEmpty()) all.add(new Row(null, i));
        return all;
    }

    // ---- the leaf

    static void draw(BookScreen on, GuiGraphics g, int mx, int my) {
        var font = Minecraft.getInstance().font;
        int x = on.getGuiLeft() + X, y0 = on.getGuiTop();
        on.head(g, tr("screen.queue"), X, 12, "queue.1", mx, my);
        var all = rows();
        scroll = Mth.clamp(scroll, 0, Math.max(0, all.size() - ROWS));
        for (int i = scroll; i < Math.min(all.size(), scroll + ROWS); i++) {
            var r = all.get(i);
            int y = y0 + TOP + (i - scroll) * ROW;
            boolean here = r.task != null || ClientBook.bills != null && ClientBook.bills.slot() == r.draft, hot = here && over(on, i - scroll, mx, my) && mx < x + UP - 2;
            boolean chosen = r.task == null ? here && at == null && !tool : r.task.id().equals(at);
            if (chosen || hot) g.fill(x - 3, y - 1, x + WIDE + 3, y + ROW - 2, chosen ? 0x50FFC94A : 0x30B5661A);
            if (r.task != null) task(on, g, r.task, i, x, y, mx, my, hot);
            else drawing(on, g, r.draft, here, x, y, mx, my);
        }
        if (all.size() > ROWS) { // how far down it is
            int high = ROWS * ROW - 3, bar = high * ROWS / all.size(), from = (high - bar) * scroll / (all.size() - ROWS);
            g.fill(x + WIDE + 4, y0 + TOP, x + WIDE + 6, y0 + TOP + high, 0x308E2A22);
            g.fill(x + WIDE + 4, y0 + TOP + from, x + WIDE + 6, y0 + TOP + from + bar, 0xFF8E2A22);
        }
        // All of them together.
        long lacks = 0;
        int seconds = 0;
        for (var t : ClientBook.queue.tasks()) {
            lacks += t.lacks();
            seconds += t.seconds();
        }
        int y = y0 + SUM;
        boolean chosen = BookData.ALL.equals(at), hot = overSum(on, mx, my);
        g.fill(x, y - 3, x + WIDE, y - 2, 0x508E2A22);
        if (chosen || hot) g.fill(x - 3, y - 1, x + WIDE + 3, y + 20, chosen ? 0x50FFC94A : 0x30B5661A);
        var time = Component.literal(clock(seconds));
        Hud.fit(g, font, tr("screen.queue.all"), x, y + 1, WIDE - font.width(time) - 6, 1, Reading.RUST);
        g.drawString(font, time, x + WIDE - font.width(time), y + 1, Reading.FAINT, false);
        if (lacks > 0 || !ClientBook.free()) Hud.fit(g, font, lacks > 0 ? begins(tr("bill.missing", Hud.number(lacks))) : tr("bill.ok"), x, y + 11, WIDE, 0.85f, lacks > 0 ? Reading.RUST : Reading.LEAF);
    }

    private static void task(BookScreen on, GuiGraphics g, ToClient.Task t, int i, int x, int y, int mx, int my, boolean hot) {
        var font = Minecraft.getInstance().font;
        g.renderItem(icon(t), x - 1, y + 1);
        Choosing.tiny(g, String.valueOf(i + 1), x + 17, y + 13);
        int room = UP - 23;
        boolean going = t == ClientBook.task(), stands = stands(t), lacks = t.kinds() > 0 || t.tired();
        Hud.fit(g, font, says(t), x + 20, y + 1, room, 0.8f, stands || lacks ? Reading.RUST : going ? 0xFFA86A10 : Reading.INK);
        takes(g, t, x + 20, y + 11, room, Reading.FAINT, Reading.RUST);
        if (t.done() > 0) {
            g.fill(x + 20, y + 20, x + 20 + room, y + 21, 0x40704A2C);
            g.fill(x + 20, y + 20, x + 20 + (int) ((long) room * t.done() / t.total()), y + 21, 0xFFC98A2A);
        }
        buttons(on, g, t, i, x, y, mx, my, hot);
    }

    private static boolean stands(ToClient.Task t) {
        return t.aside() || t.kept() || t.status() != Job.Status.WORKING.ordinal();
    }

    /** How it goes, or what will be missing when its turn comes. */
    static Component says(ToClient.Task t) {
        if (t == ClientBook.task() || stands(t)) return Hud.stands(t);
        return t.undo() ? tr("screen.undo") : t.kinds() > 0 ? begins(tr("bill.missing", Hud.number(t.lacks()))) : t.tired() ? tr("status.no_energy") : tr("screen.queue.next");
    }

    static Component name(ToClient.Task t) {
        return t.undo() ? tr("screen.undo") : t.rune() < 0 ? tr("screen.tab.draft") : new ItemStack(ModRegistry.PAGES.get(Page.values()[t.rune()]).get()).getHoverName();
    }

    /** What it is going to take, at a glance: what is missing comes first. */
    static void takes(GuiGraphics g, ToClient.Task t, int x, int y, int room, int ink, int bad) {
        var font = Minecraft.getInstance().font;
        int cx = x, end = x + room;
        var lines = t.lines();
        for (int k = 0; k < lines.size(); k++) {
            var l = lines.get(k);
            var n = Hud.number(l.need());
            int w = 10 + Mth.ceil(font.width(n) * 0.6f) + 3;
            if (cx + w > end) {
                Hud.fit(g, font, Component.literal("+" + (lines.size() - k)), cx, y, 12, 0.6f, ink);
                break;
            }
            g.pose().pushPose();
            g.pose().translate(cx, y, 0);
            g.pose().scale(0.55f, 0.55f, 0.55f);
            Hud.item(g, l.item(), 0, 0);
            g.pose().popPose();
            small(g, n, cx + 10, y + 2, l.missing() > 0 ? bad : ink);
            cx += w;
        }
        if (lines.isEmpty()) Hud.fit(g, font, t.undo() ? tr("screen.queue.back") : tr("bill.cuts", Hud.number(t.cuts())), x, y, room, 0.65f, ink);
    }

    private static void buttons(BookScreen on, GuiGraphics g, ToClient.Task t, int i, int x, int y, int mx, int my, boolean hot) {
        arrow(g, x + UP, y + 3, true, t.up(), button(on, i - scroll, 0, mx, my));
        arrow(g, x + UP, y + 13, false, t.down(), button(on, i - scroll, 1, mx, my));
        cross(g, x + OUT, y + 7, button(on, i - scroll, 2, mx, my));
        int size = ClientBook.queue.tasks().size();
        if (button(on, i - scroll, 0, mx, my) && i > 0) on.tip(List.of(tr(t.up() ? "screen.queue.up" : "say.same_place")));
        else if (button(on, i - scroll, 1, mx, my) && i < size - 1) on.tip(List.of(tr(t.down() ? "screen.queue.down" : "say.same_place")));
        else if (button(on, i - scroll, 2, mx, my)) on.tip(List.of(tr("screen.queue.out")));
        else if (hot) {
            on.tip(about(t, i));
        }
    }

    /** All of it in words. */
    static List<Component> about(ToClient.Task t, int i) {
        var tip = new ArrayList<Component>();
        tip.add(Component.literal(i + 1 + ". ").append(name(t)));
        tip.add(tr("bill.cuts", Words.number(t.cuts())).copy().append(", ").append(tr("bill.fills", Words.number(t.fills()))).withStyle(ChatFormatting.GRAY));
        if (t.moves() > 0) tip.add(tr("bill.moves", Words.number(t.moves())).copy().withStyle(ChatFormatting.GRAY));
        if (!ClientBook.free()) tip.add(tr("screen.energy").copy().append(": " + Words.number(t.energy())).withStyle(ChatFormatting.GRAY));
        tip.add(tr("screen.queue.time").copy().append(": " + clock(t.seconds())).withStyle(ChatFormatting.GRAY));
        return tip;
    }

    private static void drawing(BookScreen on, GuiGraphics g, int draft, boolean here, int x, int y, int mx, int my) {
        var font = Minecraft.getInstance().font;
        var d = ClientBook.drafts[draft];
        g.renderItem(new ItemStack(ModRegistry.PAGES.get(Page.STAKE).get()), x - 1, y + 1);
        var where = !d.here() ? tr("screen.draft.elsewhere") : here ? tr("screen.draft.here") : tr("screen.draft.away", (int) Draft.distance(d.map.bounds(), Minecraft.getInstance().player.blockPosition()));
        Hud.fit(g, font, tr("screen.draft.slot", draft + 1).copy().append(": ").append(where), x + 20, y + 1, UP - 23, 0.8f, here ? Reading.LEAF : Reading.FAINT);
        Hud.fit(g, font, tr("hud.blocks.few", Hud.number(d.map.built())), x + 20, y + 11, OUT - 22, 0.65f, Reading.FAINT);
        int i = (y - on.getGuiTop() - TOP) / ROW;
        boolean put = here && (button(on, i, 0, mx, my) || button(on, i, 1, mx, my));
        if (here) arrow(g, x + UP, y + 8, true, true, put);
        cross(g, x + OUT, y + 7, button(on, i, 2, mx, my));
        if (put) on.tip(List.of(tr("screen.queue.put")));
        else if (button(on, i, 2, mx, my)) on.tip(List.of(tr("screen.erase")));
    }

    static ItemStack icon(ToClient.Task t) {
        if (t.undo()) return new ItemStack(ModRegistry.HOURGLASS.get());
        return new ItemStack(ModRegistry.PAGES.get(t.rune() < 0 || t.rune() >= Page.values().length ? Page.STAKE : Page.values()[t.rune()]).get());
    }

    /** Minutes and seconds, and hours when there are any. */
    static String clock(int seconds) {
        return seconds >= 3600 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60) : String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static void small(GuiGraphics g, String s, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.6f, 0.6f, 1);
        g.drawString(Minecraft.getInstance().font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    private static void arrow(GuiGraphics g, int x, int y, boolean up, boolean may, boolean hot) {
        int c = !may ? 0x409A7A52 : hot ? Reading.RUST : 0xFF9A7A52;
        for (int i = 0; i < 4; i++) g.fill(x + 3 - i, y + (up ? i : 3 - i), x + 4 + i, y + (up ? i : 3 - i) + 1, c);
    }

    static void cross(GuiGraphics g, int x, int y, boolean hot) {
        int c = hot ? Reading.RUST : 0xFF9A7A52;
        for (int i = 0; i < 7; i++) {
            g.fill(x + i, y + i, x + i + 1, y + i + 1, c);
            g.fill(x + 6 - i, y + i, x + 7 - i, y + i + 1, c);
        }
    }

    // ---- the mouse

    private static boolean over(BookScreen on, int row, double mx, double my) {
        int x = on.getGuiLeft() + X, y = on.getGuiTop() + TOP + row * ROW;
        return mx >= x - 3 && mx < x + WIDE + 3 && my >= y - 1 && my < y + ROW - 1;
    }

    private static boolean overSum(BookScreen on, double mx, double my) {
        int x = on.getGuiLeft() + X, y = on.getGuiTop() + SUM;
        return mx >= x - 3 && mx < x + WIDE + 3 && my >= y - 1 && my < y + 20;
    }

    /** Whether the pointer is over one of the three things at the end of a row: up, down, out. */
    private static boolean button(BookScreen on, int row, int which, double mx, double my) {
        int x = on.getGuiLeft() + X + (which == 2 ? OUT : UP), y = on.getGuiTop() + TOP + row * ROW + (which == 0 ? 0 : which == 1 ? 11 : 4);
        return mx >= x - 1 && mx < x + 9 && my >= y && my < y + (which == 2 ? 14 : 11);
    }

    /** Whether the click was for something here. */
    static boolean click(BookScreen on, double mx, double my) {
        if (overSum(on, mx, my)) {
            look(BookData.ALL);
            return true;
        }
        var all = rows();
        for (int i = scroll; i < Math.min(all.size(), scroll + ROWS); i++) {
            if (!over(on, i - scroll, mx, my)) continue;
            var t = all.get(i).task;
            if (button(on, i - scroll, 2, mx, my)) {
                if (t == null) ClientBook.act(ToServer.Action.FORGET, all.get(i).draft);
                else Net.toServer(new ToServer.Task(ToServer.With.OUT, t.id()));
            } else if (t == null) {
                if (ClientBook.bills == null || ClientBook.bills.slot() != all.get(i).draft) return false;
                if (button(on, i - scroll, 0, mx, my) || button(on, i - scroll, 1, mx, my)) ClientBook.act(ToServer.Action.EXECUTE);
                else look(null);
            } else if (button(on, i - scroll, 0, mx, my)) Net.toServer(new ToServer.Task(ToServer.With.UP, t.id()));
            else if (button(on, i - scroll, 1, mx, my)) Net.toServer(new ToServer.Task(ToServer.With.DOWN, t.id()));
            else look(t.id());
            return true;
        }
        return false;
    }

    static void scroll(int by) {
        scroll = Math.max(0, scroll + by);
    }

    /** With a capital, where nothing comes before it. */
    static Component begins(Component c) {
        var s = c.getString();
        return s.isEmpty() ? c : Component.literal(s.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + s.substring(1));
    }

    private static Component tr(String key, Object... with) {
        return Component.translatable("runo." + key, with);
    }
}
