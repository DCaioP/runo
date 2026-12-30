package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import runo.core.Bill;
import runo.core.Choice;
import runo.core.Cost;
import runo.core.Family;
import runo.core.Mix;
import runo.core.Op;
import runo.core.Terrain;
import runo.net.Net;
import runo.net.ToServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The leaf where a block is changed for another: those of one line of the bill, or what is in the palette of the moss. What there is enough of comes first. */
final class Choosing {
    static final int SEARCH = 51;
    private static final int COLS = 6, ROWS = 7, STEP = 19, X = Reading.LEFT + 2, TOP = 67, SMALL = 14, FILLERS = 8;
    /** What is in so many names that it says nothing. */
    private static final Set<String> COMMON = Set.of("block", "of", "the");

    /** Asked for with the key of the tool, so there is no other leaf to go back to. */
    final boolean straight;
    /** What a rune works with is chosen, and not a block of what is drawn. */
    final boolean palette;
    /** For the seed it is plants. */
    private final boolean plants = ClientBook.page() == runo.book.Page.SEED;
    /** The work whose block is changed; null for the drawing at hand. */
    @Nullable private final java.util.UUID work;
    /** The line of the bill: loose, or an item. */
    private boolean loose;
    private Item line;
    /** Which of the blocks of that line, when there are more: grass is on the line of dirt. */
    private Block from = Blocks.AIR;
    private Map<Block, Integer> there = Map.of();
    /** Everything that is drawn, whatever line it is on. */
    private Map<Block, Integer> all = Map.of();
    private long thereAt = -1;
    @Nullable private ClientBook.Drawn thereIn;
    private boolean blank = true;
    private double gone = -1;
    /** The other shapes of the same material, which go along. */
    private final Kin kin = new Kin();
    /** Or none of it at all. */
    private final Without without = new Without();

    private final List<Block> offers = plants ? runo.core.Plants.all() : Choice.all();
    private final Map<Item, Integer> bag = new HashMap<>();
    private List<Block> found = List.of();
    /** What else is there was not told yet when they were put in order. After that they stay where they are, under the hand that is about to take one. */
    private boolean blind;
    @Nullable private String asked;
    private int scroll;
    /** Where the pointer was when a block was taken. */
    private int clickX = -1, clickY = -1;

    private Choosing(boolean palette, boolean straight, boolean loose, Item line, @Nullable java.util.UUID work) {
        this.work = work;
        this.palette = palette;
        this.straight = straight;
        this.loose = loose;
        this.line = line;
    }

    static Choosing palette(boolean straight) {
        return new Choosing(true, straight, false, Items.AIR, null);
    }

    /** Null for what is not a block that could be another, such as the water of a river. What only grows cannot be another either, but it can be left out. */
    @Nullable
    static Choosing of(ItemStack line, @Nullable java.util.UUID work) {
        return line.isEmpty() || line.is(Items.BONE_MEAL) || Block.byItem(line.getItem()) != Blocks.AIR ? new Choosing(false, false, line.isEmpty(), line.getItem(), work) : null;
    }

    /** What it was of is no longer there: it was handed over, or it is done. */
    boolean idle() {
        return !palette && drawn() == null;
    }

    @Nullable
    private ClientBook.Drawn drawn() {
        if (work != null) return ClientBook.pending.get(work);
        int slot = ClientBook.bills == null ? -1 : ClientBook.bills.slot();
        return slot < 0 ? null : ClientBook.drafts[slot];
    }

    boolean isOf(ItemStack l) {
        return !palette && (loose ? l.isEmpty() : l.is(line));
    }

    /** There has been nothing left to change for a while. */
    boolean over() {
        return gone >= 0 && Light.time() - gone > 1.5;
    }

    private List<BlockState> mix() {
        return ClientBook.book == null ? List.of() : plants ? ClientBook.book.plants() : ClientBook.book.palette();
    }

    // ---- what there is

    /** The blocks of the drawing that are on that line, the most common first. */
    private void look() {
        if (palette) return;
        var drawn = drawn();
        if (thereIn == drawn && thereAt == (drawn == null ? 0 : drawn.version)) return;
        thereAt = drawn == null ? 0 : drawn.version;
        thereIn = drawn;
        var count = new HashMap<Block, Integer>();
        all = new HashMap<>();
        var lines = new HashMap<BlockState, Item>();
        if (drawn != null) {
            var map = drawn.map;
            for (var e : map.cells.long2ObjectEntrySet()) {
                var s = e.getValue();
                if (s.isAir() || map.loose.contains(e.getLongKey()) != loose) continue;
                var on = loose ? Items.AIR : lines.computeIfAbsent(s, Bill::line);
                if (!loose && on == Items.AIR) continue; // the upper half of a door
                int n = loose ? 1 : Cost.of(s).item().getCount();
                if (!loose) all.merge(s.getBlock(), n, Integer::sum);
                if (loose || on == line) count.merge(loose ? Blocks.AIR : s.getBlock(), n, Integer::sum);
            }
        }
        there = new LinkedHashMap<>();
        count.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue().reversed()).forEach(e -> there.put(e.getKey(), e.getValue()));
        gone = !there.isEmpty() ? -1 : gone < 0 ? Light.time() : gone;
        if (!there.containsKey(from) && !there.isEmpty()) take(there.keySet().iterator().next());
        else if (!there.isEmpty() && blank) asked = null; // now it is known how many it takes
        blank = there.isEmpty();
        if (!blank && !loose) kin.look(all, from);
    }

    private void take(Block b) {
        from = b;
        asked = null;
        scroll = 0;
        kin.look(all, b);
    }

    /** What only grows: nothing else can be there for it. */
    private boolean grown() {
        return !palette && !loose && line == Items.BONE_MEAL;
    }

    /** What is under the ground where nobody sees it can be anything, so there is no sense in having none of it. */
    private boolean leaves() {
        return !palette && !loose;
    }

    /** Where the way to leave it out is, and the first row of what is on offer. */
    private int first() {
        return kin.any() ? TOP + Kin.HIGH : TOP;
    }

    /** Where what is on offer begins, and how much of it is seen: less, when there is a family over it. */
    private int top() {
        return leaves() ? first() + Without.HIGH : first();
    }

    private int rows() {
        return ROWS - (kin.any() ? 1 : 0) - (leaves() ? 1 : 0);
    }

    private static Set<String> words(Block b) {
        var w = new java.util.HashSet<>(List.of(BuiltInRegistries.BLOCK.getKey(b).getPath().split("_")));
        w.removeAll(COMMON);
        return w;
    }

    /** How many of them can be had for this: carried, stored or about to be cut, and not needed by another line. */
    private long spare(Block b) {
        if (ClientBook.free()) return 0; // nobody counts: any of them will do
        if (palette || ClientBook.stores == null) return bag.getOrDefault(b.asItem(), 0);
        var on = Bill.line(b.defaultBlockState());
        var s = ClientBook.stores.of(on);
        if (s == null) return 0;
        long n = on == line && !loose ? s.spare() + there.getOrDefault(from, 0) : s.spare(); // what is paid with the same is only moved about
        return Math.max(0, !loose && on != line && Bill.isFiller(on) ? Math.min(n, ClientBook.stores.slack()) : n);
    }

    /** Whether one click on it would be enough. */
    private boolean enough(Block b) {
        return !palette && !there.isEmpty() && spare(b) >= there.getOrDefault(from, 0);
    }

    /** First what there is enough of, then what there is some of, what goes by a similar name, and then everything else. */
    private void search(String text) {
        text = text.trim().toLowerCase(Locale.ROOT);
        if (text.equals(asked) && !(blind && ClientBook.stores != null)) return;
        if (!text.equals(asked)) scroll = 0;
        asked = text;
        blind = ClientBook.stores == null;
        var of = palette || loose ? null : Kin.family().place(from);
        boolean button = of != null && of.kind() == Family.Kind.BUTTON; // it stands in nobody's way, so another one can be there as well
        if (grown()) {
            found = List.of();
            return;
        }
        found = search(button ? java.util.stream.Stream.concat(Kin.family().all(Family.Kind.BUTTON).stream(), offers.stream()).toList() : offers, b -> {
            var s = b.defaultBlockState();
            return palette ? plants ? runo.core.Plants.isPlant(s) : Terrain.isGround(s) : b != from && (loose || (button ? Choice.follows(s, from.defaultBlockState()) : Choice.fits(s, from.defaultBlockState())));
        }, text, from, bag);
        if (palette) return;
        var much = new HashMap<Block, Long>();
        var goes = new HashMap<Block, Integer>();
        for (var b : found) {
            much.put(b, spare(b));
            goes.put(b, kin.goes(from, b));
        }
        found.sort(Comparator.comparing((Block b) -> enough(b) ? 0 : much.get(b) == 0 || !loose && Bill.line(b.defaultBlockState()) == line ? 2 : 1).thenComparing(b -> -much.get(b)).thenComparing(b -> -goes.get(b)));
    }

    /** Those that go by that name, in the language of the game or as it calls them itself. {@code bag} is told what is carried. */
    static List<Block> search(List<Block> all, java.util.function.Predicate<Block> fits, String text, Block from, Map<Item, Integer> bag) {
        bag.clear();
        for (var s : Minecraft.getInstance().player.getInventory().items) if (!s.isEmpty()) bag.merge(s.getItem(), s.getCount(), Integer::sum);
        var like = words(from);
        var rank = new HashMap<Block, Integer>();
        var out = new ArrayList<Block>();
        for (var b : all) {
            if (!fits.test(b)) continue;
            if (!text.isEmpty() && !b.getName().getString().toLowerCase(Locale.ROOT).contains(text) && !BuiltInRegistries.BLOCK.getKey(b).toString().contains(text.replace(' ', '_'))) continue;
            out.add(b);
            rank.put(b, bag.containsKey(b.asItem()) ? -bag.get(b.asItem()) : from != Blocks.AIR && words(b).stream().anyMatch(like::contains) ? 1 : 2);
        }
        out.sort(Comparator.comparing(rank::get)); // stable: the rest stays in the order of the game
        return out;
    }

    // ---- the leaf

    void draw(BookScreen on, GuiGraphics g, EditBox box, int mx, int my) {
        look();
        box.setY(on.getGuiTop() + (kin.any() ? SEARCH + Kin.HIGH : SEARCH));
        if (grown()) box.visible = false;
        search(box.getValue());
        int x0 = on.getGuiLeft() + X, y0 = on.getGuiTop();
        var font = Minecraft.getInstance().font;
        on.head(g, palette ? tr(plants ? "screen.plants" : "screen.palette") : loose ? tr("screen.choose.any") : tr("screen.choose", from.getName()), Reading.LEFT, 12, palette ? "paint.1" : "blocks.0", mx, my);
        int i = 0;
        if (loose) fillers(on, g, x0, y0 + 24, mx, my);
        if (palette) for (; i < Mix.KINDS; i++) {
            var pal = Mix.kinds(mix());
            place(g, x0 + i * STEP, y0 + 28, false);
            if (i >= pal.size()) continue;
            part(g, pal.get(i), x0 + i * STEP, y0 + 28);
            if (over(on, i, 28, mx, my)) on.tip(told(pal.get(i), true));
        }
        else if (!loose) for (var e : there.entrySet()) {
            if (i == COLS) break;
            place(g, x0 + i * STEP, y0 + 28, e.getKey() == from);
            Hud.item(g, new ItemStack(e.getKey()), x0 + i * STEP, y0 + 28);
            tiny(g, Hud.number(e.getValue()), x0 + i * STEP + 17, y0 + 41);
            if (over(on, i, 28, mx, my)) on.tip(List.of(e.getKey().getName(), Component.literal("× " + Words.number(e.getValue())).withStyle(net.minecraft.ChatFormatting.GRAY)));
            i++;
        }
        int rows = (found.size() + COLS - 1) / COLS, seen = rows(), top = top();
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows - seen));
        boolean still = there.isEmpty() || mx == clickX && my == clickY; // another one came under the pointer by itself: nobody is asking about that one
        boolean none = leaves() && !still && overFirst(on, mx, my);
        kin.draw(on, g, x0, from, still ? null : at(on, mx, my), none, mx, my);
        if (leaves()) without.draw(on, g, x0, y0 + first(), from, there.getOrDefault(from, 0), drawn(), work == null ? ClientBook.ahead() : ClientBook.before(drawn()), kin.any(), none);
        for (int n = scroll * COLS; n < Math.min(found.size(), (scroll + seen) * COLS); n++) {
            var b = found.get(n);
            int c = n % COLS, y = top + (n / COLS - scroll) * STEP;
            boolean hot = over(on, c, y, mx, my), in = palette && mix().stream().anyMatch(s -> s.is(b)), all = enough(b);
            if (hot || in) place(g, x0 + c * STEP, y0 + y, true);
            else if (all) place(g, x0 + c * STEP, y0 + y, 0x805C8A3A, 0x60C9E59A);
            g.renderItem(new ItemStack(b), x0 + c * STEP, y0 + y);
            long own = spare(b);
            if (own > 0) tiny(g, Hud.number(own), x0 + c * STEP + 17, y0 + y + 13, all ? 0xFFC8FF9A : 0xFFFFFFFF);
            if (!hot) continue;
            var tip = new ArrayList<Component>(List.of(b.getName()));
            if (palette && own > 0) tip.add(tr("screen.bill.bag").copy().append(": " + Words.number(own)).withStyle(net.minecraft.ChatFormatting.GRAY));
            else if (all) tip.add(tr("screen.choose.enough", Words.number(own)).copy().withStyle(net.minecraft.ChatFormatting.GREEN));
            else if (!palette && !there.isEmpty() && !ClientBook.free()) tip.add(tr("screen.choose.some", Words.number(own), Words.number(there.getOrDefault(from, 0))).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
            if (!still) tip.addAll(kin.told(from, b, e -> spare(e.getKey()) >= e.getValue()));
            on.tip(tip);
        }
        if (found.isEmpty()) Hud.fit(g, font, tr(grown() ? "screen.leave.only" : "screen.choose.none"), x0, y0 + top + 4, Reading.WIDE - 4, 1, Reading.FAINT);
        if (rows > seen) { // how far down it is
            int high = seen * STEP - 3, bar = Math.max(8, high * seen / rows), at = (high - bar) * scroll / (rows - seen);
            g.fill(x0 + COLS * STEP, y0 + top, x0 + COLS * STEP + 2, y0 + top + high, 0x308E2A22);
            g.fill(x0 + COLS * STEP, y0 + top + at, x0 + COLS * STEP + 2, y0 + top + at + bar, 0xFF8E2A22);
        }
    }

    /** What may lie where nobody sees it: all of it serves, and what there is of it comes first. The rest is only faint. */
    private void fillers(BookScreen on, GuiGraphics g, int x0, int y0, int mx, int my) {
        int i = 0;
        for (var b : fillers()) {
            if (i == 2 * FILLERS) break;
            int x = x0 + i % FILLERS * SMALL, y = y0 + i / FILLERS * SMALL;
            i++;
            long own = ClientBook.stores == null || ClientBook.stores.of(b.asItem()) == null ? 0 : ClientBook.stores.of(b.asItem()).all();
            if (own > 0) g.fill(x - 1, y - 1, x + 12, y + 12, 0x60C9E59A);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.7f, 0.7f, 0.7f);
            g.renderItem(new ItemStack(b), 0, 0);
            g.pose().popPose();
            boolean free = ClientBook.free();
            if (own == 0 && !free) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 150);
                g.fill(x - 1, y - 1, x + 12, y + 12, 0xA0E9D8AE);
                g.pose().popPose();
            }
            if (mx >= x - 1 && mx < x + 12 && my >= y - 1 && my < y + 12)
                on.tip(free ? List.of(b.getName()) : List.of(b.getName(), tr(own > 0 ? "screen.choose.have" : "screen.choose.none_of", Words.number(own)).copy().withStyle(own > 0 ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GRAY)));
        }
    }

    /** All that serves where it is buried, what there is the most of first. */
    static List<Block> fillers() {
        var all = new ArrayList<Block>();
        for (var b : Bill.fillers()) if (b.asItem() != Items.AIR) all.add(b);
        var s = ClientBook.stores;
        if (s != null) all.sort(Comparator.comparing(b -> s.of(b.asItem()) == null ? 0 : -s.of(b.asItem()).all()));
        return all;
    }

    static void place(GuiGraphics g, int x, int y, boolean on) {
        place(g, x, y, on ? 0xFFB5661A : 0x40704A2C, on ? 0xFFF6E2A8 : 0x30FFF3C4);
    }

    private static void place(GuiGraphics g, int x, int y, int edge, int inside) {
        panel(g, x - 1, y - 1, x + 17, y + 17, edge, inside);
    }

    static void panel(GuiGraphics g, int x0, int y0, int x1, int y1, int edge, int inside) {
        g.fill(x0, y0, x1, y1, edge);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, inside);
    }

    static void tiny(GuiGraphics g, String s, int right, int y) {
        tiny(g, s, right, y, 0xFFFFFFFF);
    }

    private static void tiny(GuiGraphics g, String s, int right, int y, int color) {
        var f = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(right - f.width(s) * 0.6f, y, 200);
        g.pose().scale(0.6f, 0.6f, 1);
        g.drawString(f, s, 0, 0, color, true);
        g.pose().popPose();
    }

    /** A block of the mix, and how many parts of it there are. */
    static void part(GuiGraphics g, BlockState s, int x, int y) {
        g.renderItem(new ItemStack(s.getBlock()), x, y);
        int n = Mix.parts(ClientBook.mix(), s);
        if (n > 1) tiny(g, "× " + n, x + 17, y + 12);
    }

    static List<Component> told(BlockState s, boolean here) {
        var mix = ClientBook.mix();
        var l = new ArrayList<Component>();
        var name = s.getBlock().getName();
        if (Mix.kinds(mix).size() > 1) {
            name.append(Component.literal("  " + Math.round(100f * Mix.parts(mix, s) / mix.size()) + "%").withStyle(net.minecraft.ChatFormatting.GOLD));
            l.add(tr("screen.palette.more").copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        l.add(0, name);
        if (here) l.add(tr("screen.palette.off").copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        return l;
    }

    static void weigh(BlockState s, int by) {
        int n = Mix.parts(ClientBook.mix(), s);
        if (n + by < 1 || n + by > Mix.PARTS) return;
        Net.toServer(new ToServer.Weigh(s, by));
        Chime.note(n + by, 0.5f);
    }

    /** The wheel over a block of the mix. */
    boolean weigh(BookScreen on, double mx, double my, int by) {
        if (!palette) return false;
        var pal = Mix.kinds(mix());
        for (int i = 0; i < pal.size(); i++) if (over(on, i, 28, mx, my)) {
            weigh(pal.get(i), by);
            return true;
        }
        return false;
    }

    private static Component tr(String key, Object... with) {
        return Component.translatable("runo." + key, with);
    }

    // ---- the mouse

    private static boolean over(BookScreen on, int column, int y, double mx, double my) {
        int x = on.getGuiLeft() + X + column * STEP;
        return mx >= x - 1 && mx < x + 18 && my >= on.getGuiTop() + y - 1 && my < on.getGuiTop() + y + 18;
    }

    private boolean overFirst(BookScreen on, double mx, double my) {
        int x = on.getGuiLeft() + X - 1, y = on.getGuiTop() + first() - 1;
        return mx >= x && mx < x + Reading.WIDE - 1 && my >= y && my < y + Without.HIGH - 1;
    }

    /** The block on offer under the pointer. */
    @Nullable
    private Block at(BookScreen on, double mx, double my) {
        for (int c = 0; c < COLS; c++) for (int r = 0; r < rows(); r++) {
            int n = (scroll + r) * COLS + c;
            if (n < found.size() && over(on, c, top() + r * STEP, mx, my)) return found.get(n);
        }
        return null;
    }

    /** Whether the click was for something here. */
    boolean click(BookScreen on, double mx, double my) {
        if (kin.click(on, mx, my)) {
            asked = null;
            return true;
        }
        for (int c = 0; c < COLS; c++) {
            if (over(on, c, 28, mx, my)) {
                if (palette) {
                    var pal = Mix.kinds(mix());
                    if (c >= pal.size()) return false;
                    Net.toServer(new ToServer.Pick(pal.get(c)));
                    return true;
                }
                if (loose || c >= there.size()) return false;
                take(there.keySet().stream().skip(c).findFirst().orElse(from));
                return true;
            }
        }
        if (leaves() && overFirst(on, mx, my)) {
            if (there.isEmpty() || without.done()) return false;
            without.go(work, from, drawn());
            clickX = (int) mx;
            clickY = (int) my;
            return true;
        }
        var b = at(on, mx, my);
        if (b == null) return false;
        choose(b);
        clickX = (int) mx;
        clickY = (int) my;
        return true;
    }

    private void choose(Block b) {
        var to = b.defaultBlockState();
        if (palette) {
            var had = mix().stream().filter(s -> s.is(b)).findFirst().orElse(null);
            Net.toServer(new ToServer.Pick(had == null ? to : had));
            return;
        }
        if (there.isEmpty()) return;
        var with = kin.with(from, b);
        Net.toServer(new ToServer.Swap(work, loose, with));
        kin.go(with);
        // The leaf goes along with them: another one can be tried right away.
        loose = false;
        line = Bill.line(to);
        thereAt = -1;
        there = Map.of();
        blank = true;
        gone = Light.time();
        from = b;
        asked = null;
    }

    void scroll(int by) {
        scroll = Math.max(0, scroll + by);
    }
}
