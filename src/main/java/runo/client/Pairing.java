package runo.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.core.Choice;
import runo.core.Mask;
import runo.core.Mix;
import runo.core.Op;
import runo.core.Pairs;
import runo.core.Soil;
import runo.net.Net;
import runo.net.ToServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * This block becomes that one: on the right the blocks there are where the moss is about to go, each with what it turns into, and what has nothing beside it is never painted. A click on one of them opens, on the
 * left, everything it could become. Under them is where the moss paints at all.
 */
final class Pairing {
    private static final int X = Reading.RIGHT, WIDE = Reading.WIDE, SWITCH = 27, TOP = 43, STEP = 19, ROWS = 6, WHERE = 164, CHIPS = 177, CHIP = 24;
    private static final int LEFT = Reading.LEFT + 2, COLS = 6, SEEN = 7, QUICK = 28, HALF = 57, GRID = 67;
    /** How long it may take in one picture to count what there is, and how far around it is looked at when nothing is marked. */
    private static final long SPEND = 5_000_000;
    private static final int AROUND = 10;

    /** What is looked through, and how far that has come. */
    @Nullable private BoundingBox area;
    private Soil soil;
    private long next;
    private final Map<Block, Integer> there = new HashMap<>();
    /** The one that was pointed at when the book was opened: it is the first of all. */
    @Nullable private Block pointed;
    private List<Block> rows = List.of();
    private int from;

    /** The one that is about to become something. */
    @Nullable private Block of;
    private List<Block> found = List.of();
    private final Map<Item, Integer> bag = new HashMap<>();
    @Nullable private String asked;
    private int scroll;
    private final List<Block> offers = Choice.all();

    /** Whether the moss is what is being used. */
    static boolean there() {
        return ClientBook.rune() == Page.MOSS;
    }

    boolean choosing() {
        return of != null;
    }

    void back() {
        of = null;
    }

    // ---- what there is

    private void look() {
        var mc = Minecraft.getInstance();
        if (area == null) {
            var at = Gesture.aim == null ? mc.player.blockPosition().below() : Gesture.aim.getBlockPos();
            var land = Gesture.view(at);
            soil = new Soil(land);
            var s = Gesture.aim == null ? null : soil.at(at.getX(), at.getY(), at.getZ());
            pointed = s != null && Pairs.can(s) ? s.getBlock() : null;
            var marked = ClientBook.selection();
            int r = Math.max(AROUND, Gesture.size(Page.MOSS) + 4);
            area = marked != null && (Gesture.aim == null || at.getX() >= marked.minX() && at.getX() <= marked.maxX() && at.getZ() >= marked.minZ() && at.getZ() <= marked.maxZ()) ? marked : new BoundingBox(at).inflatedBy(r);
            order();
        }
        long all = (long) area.getXSpan() * area.getZSpan() * area.getYSpan(), until = System.nanoTime() + SPEND;
        if (next >= all) return;
        var p = new BlockPos.MutableBlockPos();
        for (; next < all; next++) {
            if ((next & 255) == 0 && System.nanoTime() > until) break;
            p.set(area.minX() + (int) (next % area.getXSpan()), area.minY() + (int) (next / area.getXSpan() / area.getZSpan()), area.minZ() + (int) (next / area.getXSpan() % area.getZSpan()));
            var s = soil.at(p.getX(), p.getY(), p.getZ());
            if (!s.isAir() && Pairs.can(s) && Op.exposed(soil.land(), p.getX(), p.getY(), p.getZ())) there.merge(s.getBlock(), 1, Integer::sum);
        }
        order();
    }

    /** The one that was pointed at, those that become something, and then the most common ones. Once it is all counted they stay where they are, under the hand that is about to take one. */
    private void order() {
        var l = new ArrayList<>(there.keySet());
        for (var b : ClientBook.pairs.to().keySet()) if (!there.containsKey(b)) l.add(b);
        if (pointed != null && !l.contains(pointed)) l.add(pointed);
        l.sort(Comparator.comparing((Block b) -> b == pointed ? 0 : ClientBook.pairs.to().containsKey(b) ? 1 : 2).thenComparing(b -> -there.getOrDefault(b, 0)).thenComparing(b -> b.getName().getString()));
        rows = l;
    }

    // ---- the leaf on the right

    void draw(BookScreen on, GuiGraphics g, int mx, int my) {
        look();
        var font = Minecraft.getInstance().font;
        var pairs = ClientBook.pairs;
        int x0 = on.getGuiLeft() + X, y0 = on.getGuiTop();
        on.head(g, tr("pairs.title"), X, 12, "paint.9", mx, my);
        boolean any = !pairs.to().isEmpty(), over = over(on, X, SWITCH - 2, WIDE - 34, 12, mx, my);
        lever(g, x0, y0 + SWITCH, pairs.on(), any ? over : false, any);
        Hud.fit(g, font, tr(pairs.on() ? "pairs.only" : any ? "pairs.off" : "pairs.none"), x0 + 20, y0 + SWITCH, WIDE - 20 - (any ? 16 : 0), 0.85f, pairs.on() ? Reading.RUST : Reading.FAINT);
        if (over && any) on.tip(List.of(tr("pairs.only"), tr(pairs.on() ? "pairs.turn_off" : "pairs.turn_on").copy().withStyle(ChatFormatting.GRAY)));
        if (any) { // out with all of them
            boolean hot = over(on, X + WIDE - 12, SWITCH - 2, 12, 12, mx, my);
            g.drawString(font, "✕", x0 + WIDE - 8, y0 + SWITCH, hot ? Pen.EMBER | 0xFF000000 : Reading.FAINT, false);
            if (hot) on.tip(List.of(tr("pairs.clear")));
        }
        from = Mth.clamp(from, 0, Math.max(0, rows.size() - ROWS));
        for (int i = from; i < Math.min(rows.size(), from + ROWS); i++) row(on, g, rows.get(i), x0, y0 + TOP + (i - from) * STEP, i == row(on, mx, my), mx, my);
        if (rows.isEmpty()) Hud.fit(g, font, tr("pairs.nothing"), x0, y0 + TOP + 4, WIDE, 0.85f, Reading.FAINT);
        if (rows.size() > ROWS) { // how far down it is
            int high = ROWS * STEP - 3, bar = Math.max(8, high * ROWS / rows.size()), at = (high - bar) * from / (rows.size() - ROWS);
            g.fill(x0 + WIDE + 1, y0 + TOP, x0 + WIDE + 3, y0 + TOP + high, 0x308E2A22);
            g.fill(x0 + WIDE + 1, y0 + TOP + at, x0 + WIDE + 3, y0 + TOP + at + bar, 0xFF8E2A22);
        }
        where(on, g, x0, y0, mx, my);
    }

    private void row(BookScreen on, GuiGraphics g, Block b, int x, int y, boolean hot, int mx, int my) {
        var font = Minecraft.getInstance().font;
        var to = ClientBook.pairs.to().get(b);
        boolean live = to != null && ClientBook.pairs.on(), is = b == of;
        if (hot || is) g.fill(x - 2, y - 2, x + WIDE, y + STEP - 2, is ? 0x60F6C45A : 0x30B5661A);
        Choosing.place(g, x, y, is);
        g.renderItem(new ItemStack(b), x, y);
        int n = there.getOrDefault(b, 0), room = WIDE - 54;
        Hud.fit(g, font, b.getName(), x + 20, y, room, 0.8f, live ? Reading.RUST : Reading.INK);
        Hud.fit(g, font, n > 0 ? Component.literal("× " + Hud.number(n)) : tr("pairs.not_here"), x + 20, y + 8, room, 0.7f, Reading.FAINT);
        int tx = x + WIDE - 18, arrow = to == null ? 0x60000000 | Reading.FAINT & 0xFFFFFF : Reading.RUST;
        g.drawString(font, "→", tx - 11, y + 4, arrow, false);
        Choosing.place(g, tx, y, to != null);
        if (to == Pairs.MIX) mix(g, tx, y);
        else if (to != null) g.renderItem(new ItemStack(to), tx, y);
        if (!hot) return;
        var tip = new ArrayList<Component>();
        tip.add(b.getName().append(to == null ? Component.empty() : Component.literal(" → ").append(to == Pairs.MIX ? tr("pairs.mix") : to.getName()).withStyle(ChatFormatting.GOLD)));
        tip.add(tr(to != null ? "pairs.row.change" : ClientBook.pairs.on() ? "pairs.row.stays" : "pairs.row.new").copy().withStyle(ChatFormatting.GRAY));
        if (to != null) tip.add(tr("pairs.row.drop").copy().withStyle(ChatFormatting.GRAY));
        on.tip(tip);
    }

    /** What is in the mix, one after the other. */
    private static void mix(GuiGraphics g, int x, int y) {
        var pal = Mix.kinds(ClientBook.book == null ? List.of() : ClientBook.book.palette());
        if (pal.isEmpty()) Modes.picture(g, "mix", x, y, 16);
        else g.renderItem(new ItemStack(pal.get((int) (Light.time() * 1.2) % pal.size()).getBlock()), x, y);
        Choosing.tiny(g, "+", x + 17, y + 11);
    }

    private static void lever(GuiGraphics g, int x, int y, boolean on, boolean hot, boolean any) {
        int edge = on ? 0xFFB5661A : any ? 0xFF8A6A42 : 0x608A6A42;
        Choosing.panel(g, x, y - 1, x + 16, y + 8, hot ? 0xFFD98A2E : edge, on ? 0xFFF6C45A : 0x40FFF3C4);
        g.fill(on ? x + 9 : x + 2, y + 1, on ? x + 14 : x + 7, y + 6, edge);
    }

    /** Where it paints: the four of them, each a picture. */
    private void where(BookScreen on, GuiGraphics g, int x0, int y0, int mx, int my) {
        var font = Minecraft.getInstance().font;
        boolean idle = ClientBook.pairs.on() && Masks.where == Mask.AUTO; // the pairs have said it all
        g.fill(x0, y0 + WHERE - 5, x0 + WIDE, y0 + WHERE - 4, 0x308E2A22);
        Hud.fit(g, font, tr("mask.where", tr("mask." + Masks.where)), x0, y0 + WHERE, WIDE, 0.9f, Reading.INK);
        for (int i = 0; i < Mask.WAYS; i++) {
            int x = x0 + i * CHIP;
            boolean is = i == Masks.where, hot = chip(on, mx, my) == i;
            Choosing.panel(g, x, y0 + CHIPS, x + CHIP - 3, y0 + CHIPS + 20, is ? 0xFFB5661A : hot ? 0xA0B5661A : 0x40704A2C, is ? 0xFFF6E2A8 : 0x60FFF3C4);
            Modes.picture(g, Masks.picture(i), x + 1, y0 + CHIPS + 1, 18);
            if (hot) on.tip(List.of(tr("mask." + i), tr(i == Mask.AUTO && idle ? "mask.told.pairs" : "mask.told." + i).copy().withStyle(ChatFormatting.GRAY)));
        }
    }

    // ---- the leaf on the left: what it could become

    private void search(String text) {
        text = text.trim().toLowerCase(Locale.ROOT);
        if (text.equals(asked)) return;
        asked = text;
        scroll = 0;
        var s = of.defaultBlockState();
        var kin = Kin.family();
        var mine = kin.place(of);
        found = Choosing.search(offers, b -> {
            if (b == of || !Pairs.can(s, b.defaultBlockState())) return false;
            var other = kin.place(b);
            return Pairs.whole(s) || mine == null || other != null && other.kind() == mine.kind(); // stairs for stairs
        }, text, of, bag);
    }

    void choose(BookScreen on, GuiGraphics g, EditBox box, int mx, int my) {
        box.setY(on.getGuiTop() + Choosing.SEARCH);
        search(box.getValue());
        var font = Minecraft.getInstance().font;
        int x0 = on.getGuiLeft() + LEFT, y0 = on.getGuiTop();
        var to = ClientBook.pairs.to().get(of);
        on.head(g, tr("pairs.becomes"), Reading.LEFT, 12, "paint.9", mx, my);
        for (int i = 0; i < 2; i++) {
            int x = x0 + i * HALF;
            boolean is = i == 0 ? to == null : to == Pairs.MIX, hot = over(on, LEFT + i * HALF, QUICK - 1, HALF - 2, 19, mx, my);
            Choosing.place(g, x, y0 + QUICK, is || hot);
            if (i == 0) g.renderItem(new ItemStack(of), x, y0 + QUICK);
            else mix(g, x, y0 + QUICK);
            var says = tr(i == 0 ? "pairs.stays" : "pairs.mix");
            Hud.fit(g, font, says, x + 20, y0 + QUICK + 4, HALF - 23, 0.75f, is ? Reading.RUST : hot ? Reading.INK : Reading.FAINT);
            if (hot) on.tip(List.of(says, tr(i == 0 ? "pairs.stays.told" : "pairs.mix.told").copy().withStyle(ChatFormatting.GRAY)));
        }
        int all = (found.size() + COLS - 1) / COLS;
        scroll = Mth.clamp(scroll, 0, Math.max(0, all - SEEN));
        for (int n = scroll * COLS; n < Math.min(found.size(), (scroll + SEEN) * COLS); n++) {
            var b = found.get(n);
            int x = x0 + n % COLS * STEP, y = y0 + GRID + (n / COLS - scroll) * STEP;
            boolean hot = n == offer(on, mx, my);
            if (hot || b == to) Choosing.place(g, x, y, true);
            g.renderItem(new ItemStack(b), x, y);
            int own = bag.getOrDefault(b.asItem(), 0);
            if (own > 0) Choosing.tiny(g, Hud.number(own), x + 17, y + 13);
            if (hot) on.tip(own > 0 ? List.of(b.getName(), tr("screen.bill.bag").copy().append(": " + Words.number(own)).withStyle(ChatFormatting.GRAY)) : List.of(b.getName()));
        }
        if (found.isEmpty()) g.drawString(font, tr("screen.choose.none"), x0, y0 + GRID + 4, Reading.FAINT, false);
        if (all > SEEN) {
            int high = SEEN * STEP - 3, bar = Math.max(8, high * SEEN / all), at = (high - bar) * scroll / (all - SEEN);
            g.fill(x0 + COLS * STEP, y0 + GRID, x0 + COLS * STEP + 2, y0 + GRID + high, 0x308E2A22);
            g.fill(x0 + COLS * STEP, y0 + GRID + at, x0 + COLS * STEP + 2, y0 + GRID + at + bar, 0xFF8E2A22);
        }
    }

    // ---- the mouse

    private static boolean over(BookScreen on, int x, int y, int w, int h, double mx, double my) {
        return mx >= on.getGuiLeft() + x && mx < on.getGuiLeft() + x + w && my >= on.getGuiTop() + y && my < on.getGuiTop() + y + h;
    }

    private int row(BookScreen on, double mx, double my) {
        int r = Mth.floor((my - on.getGuiTop() - TOP + 2) / STEP);
        return r >= 0 && r < ROWS && from + r < rows.size() && over(on, X - 2, TOP - 2, WIDE + 2, ROWS * STEP, mx, my) ? from + r : -1;
    }

    private static int chip(BookScreen on, double mx, double my) {
        int c = Mth.floor((mx - on.getGuiLeft() - X) / CHIP);
        return c >= 0 && c < Mask.WAYS && over(on, X + c * CHIP, CHIPS, CHIP - 3, 20, mx, my) ? c : -1;
    }

    private int offer(BookScreen on, double mx, double my) {
        int c = Mth.floor((mx - on.getGuiLeft() - LEFT + 1) / STEP), r = Mth.floor((my - on.getGuiTop() - GRID + 1) / STEP), n = (scroll + r) * COLS + c;
        return c >= 0 && c < COLS && r >= 0 && r < SEEN && n < found.size() ? n : -1;
    }

    /** Whether the click was for something here. */
    boolean click(BookScreen on, double mx, double my, int button) {
        if (of != null) {
            int n = offer(on, mx, my);
            if (n >= 0) return tell(of, found.get(n));
            for (int i = 0; i < 2; i++) if (over(on, LEFT + i * HALF, QUICK - 1, HALF - 2, 19, mx, my)) return tell(of, i == 0 ? null : Pairs.MIX);
        }
        int r = row(on, mx, my), c = chip(on, mx, my);
        if (r >= 0 && button == 1) return tell(rows.get(r), null);
        if (r >= 0) {
            of = of == rows.get(r) ? null : rows.get(r);
            asked = null;
            return true;
        }
        if (c >= 0) {
            Masks.where = c;
            return true;
        }
        if (ClientBook.pairs.to().isEmpty()) return false;
        if (over(on, X + WIDE - 12, SWITCH - 2, 12, 12, mx, my)) ClientBook.act(ToServer.Action.PAIRS, -1);
        else if (over(on, X, SWITCH - 2, WIDE - 34, 12, mx, my)) ClientBook.act(ToServer.Action.PAIRS, ClientBook.pairs.on() ? 0 : 1);
        else return false;
        return true;
    }

    private boolean tell(Block b, @Nullable Block to) {
        if (to != null || ClientBook.pairs.to().containsKey(b)) Net.toServer(new ToServer.Pair(b, to));
        return true;
    }

    boolean scroll(BookScreen on, double mx, double my, int by) {
        if (of != null && over(on, 0, 0, X - 4, Reading.TALL, mx, my)) scroll = Math.max(0, scroll - by);
        else if (over(on, X - 2, TOP - 2, WIDE + 6, ROWS * STEP, mx, my)) from = Math.max(0, from - by);
        else return false;
        return true;
    }

    private static Component tr(String key, Object... with) {
        return Component.translatable("runo." + key, with);
    }
}
