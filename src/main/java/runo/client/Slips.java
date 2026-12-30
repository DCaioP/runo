package runo.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Slips of paper that stick out of the book beside the leaf of the works: one for each thing whose blocks can be changed there, which are the drawing at hand, the rune in the hand and every
 * work that is still to be done, with what it lacks. They are also there while a block is being chosen, so it is always seen what that is for, and anything else is one click away.
 */
final class Slips {
    static final int HIGH = 22, STEP = 24, TOP = 9, MOST = 9;
    private static final int TUCK = 5, PULL = 6;

    enum Kind { DRAWING, TOOL, WORK, ALL }

    /** @param n the place of the work in the queue */
    record Slip(Kind kind, @Nullable ToClient.Task task, int n, ItemStack icon, Component name, Component says, boolean lacks) {
        Object key() {
            return task == null ? kind : task.id();
        }
    }

    /** How far each is pulled out. */
    private final Map<Object, Float> out = new HashMap<>();
    private double since = -1, last;

    /** What there is to go to. One thing alone needs no slip. */
    static List<Slip> all(Molds molds) {
        var all = new ArrayList<Slip>();
        var b = ClientBook.bills;
        if (Agenda.drawn()) {
            long lacks = ClientBook.free() ? 0 : b.lines().stream().mapToLong(ToClient.Line::missing).sum();
            var says = lacks > 0 ? missing(lacks) : tr("hud.blocks.few", Hud.number(ClientBook.drafts[b.slot()].map.built()));
            all.add(new Slip(Kind.DRAWING, null, 0, page(Page.STAKE), tr("screen.draft.slot", b.slot() + 1), says, lacks > 0));
        }
        if (Agenda.owns()) {
            var p = ClientBook.page();
            var m = molds.mold();
            all.add(new Slip(Kind.TOOL, null, 0, page(p), page(p).getHoverName(), p == Page.TRAIL && m != null ? Molds.called(m) : tr(p == Page.SEED ? "screen.plants" : "screen.palette"), false));
        }
        var tasks = ClientBook.queue.tasks();
        int room = MOST - all.size();
        boolean many = tasks.size() > room;
        for (int i = 0; i < tasks.size(); i++) {
            var t = tasks.get(i);
            int before = 0; // where there is no room for all, those that lack something come first
            for (int j = 0; many && j < tasks.size(); j++) if (j != i && (lacks(tasks.get(j)) == lacks(t) ? j < i : lacks(tasks.get(j)))) before++;
            if (many && before >= room - 1) continue;
            all.add(new Slip(Kind.WORK, t, i + 1, Agenda.icon(t), Agenda.name(t), t.kinds() > 0 && !t.undo() ? missing(t.lacks()) : Agenda.says(t), lacks(t)));
        }
        if (many) all.add(new Slip(Kind.ALL, null, 0, new ItemStack(ModRegistry.HOURGLASS.get()), tr("screen.queue.all"), Component.literal("+" + (tasks.size() - room + 1)), false));
        return all.size() > 1 ? all : List.of();
    }

    private static boolean lacks(ToClient.Task t) {
        return t.aside() || t.kinds() > 0 || t.tired();
    }

    private static Component missing(long n) {
        return Agenda.begins(tr("bill.missing", Hud.number(n)));
    }

    private static ItemStack page(Page p) {
        return new ItemStack(ModRegistry.PAGES.get(p).get());
    }

    /** As wide as there is room for beside the book; at the least, a small picture. */
    private static int wide(BookScreen on) {
        return Mth.clamp(on.width - on.getGuiLeft() - Paper.WIDTH - PULL - 2, 23, 104);
    }

    /** They are not on the leaf that is open: the next time they come out again. */
    void away() {
        since = -1;
        out.clear();
    }

    /** Before the paper, from under which they come. {@code lit}: the {@link Slip#key} of the one that is on the leaf. */
    void draw(BookScreen on, GuiGraphics g, List<Slip> all, Object lit, int mx, int my) {
        double now = Light.time();
        if (since < 0) since = last = now;
        float step = Math.min(1, (float) (now - last) * 10);
        last = now;
        var font = Minecraft.getInstance().font;
        int left = on.getGuiLeft() + Paper.WIDTH, wide = wide(on);
        for (int i = 0; i < all.size(); i++) {
            var s = all.get(i);
            boolean is = s.key().equals(lit), over = over(on, i, mx, my);
            float in = Mth.clamp((float) (now - since) * 4.5f - i * 0.3f, 0, 1), pull = out.getOrDefault(s.key(), 0f);
            in = 1 - (1 - in) * (1 - in);
            pull += ((is ? 1 : over ? 0.6f : 0) - pull) * step;
            out.put(s.key(), pull);
            float x = left + PULL * pull + (is ? 0.7f * Mth.sin((float) (now % 1000) * 1.4f) : 0) - (1 - in) * wide;
            int y = on.getGuiTop() + TOP + i * STEP;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            int end = wide;
            shape(g, 1 - TUCK, 1, end + 1, HIGH + 1, 0x40000000);
            shape(g, -TUCK, 0, end, HIGH, is ? 0xFFB5661A : over ? 0xFFA0703C : 0xFF8A6A42);
            shape(g, 1 - TUCK, 1, end - 1, HIGH - 1, is ? 0xFFF8E6B0 : over ? 0xFFF0DCAC : 0xFFDCC594);
            if (s.lacks) g.fill(end - 5, 3, end - 3, HIGH - 3, Light.fade(Reading.RUST, 0.55f + 0.45f * Light.pulse(2.6, i)));
            if (in > 0.55f) {
                float k = (in - 0.55f) / 0.45f;
                g.pose().pushPose();
                g.pose().translate(11, HIGH / 2f, 0);
                g.pose().scale(k, k, 1);
                g.renderItem(s.icon, -8, -8);
                g.pose().popPose();
                if (s.n > 0) Choosing.tiny(g, String.valueOf(s.n), 20, 14);
                int room = wide - 21 - (s.lacks ? 6 : 3);
                if (room > 20) {
                    Hud.fit(g, font, s.name, 21, 2, room, 0.75f, is ? Reading.RUST : Reading.INK);
                    Hud.fit(g, font, s.says, 21, 11, room, 0.7f, s.lacks ? Reading.RUST : Reading.FAINT);
                }
            }
            g.pose().popPose();
            g.fill(left, y, left + 2, y + HIGH, 0x30000000); // the book lies over it
            if (over) on.tip(told(s, is));
        }
    }

    private static List<Component> told(Slip s, boolean is) {
        var l = new ArrayList<Component>(s.task == null ? List.of(s.name) : Agenda.about(s.task, s.n - 1));
        l.add(s.says.copy().withStyle(s.lacks ? ChatFormatting.RED : ChatFormatting.GRAY));
        if (!is) l.add(tr("screen.slip").copy().withStyle(ChatFormatting.GOLD));
        return l;
    }

    /** With a cut tip. */
    private static void shape(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        g.fill(x0, y0, x1 - 3, y1, color);
        for (int i = 0; i < 3; i++) g.fill(x1 - 3 + i, y0 + i + 1, x1 - 2 + i, y1 - i - 1, color);
    }

    private static boolean over(BookScreen on, int i, double mx, double my) {
        int x = on.getGuiLeft() + Paper.WIDTH, y = on.getGuiTop() + TOP + i * STEP;
        return mx >= x && mx < x + wide(on) + PULL && my >= y && my < y + HIGH;
    }

    /** The one under the pointer. */
    @Nullable
    static Slip at(BookScreen on, List<Slip> all, double mx, double my) {
        for (int i = 0; i < all.size(); i++) if (over(on, i, mx, my)) return all.get(i);
        return null;
    }

    static Rect2i room(BookScreen on, List<Slip> all) {
        return new Rect2i(on.getGuiLeft() + Paper.WIDTH, on.getGuiTop() + TOP, wide(on) + PULL + 1, all.size() * STEP);
    }

    private static Component tr(String key, Object... with) {
        return Component.translatable("runo." + key, with);
    }
}
