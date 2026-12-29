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

/** The leaf where a block is changed for another: those of one line of the bill, or what is in the palette of the moss. */
final class Choosing {
    static final int SEARCH = 51;
    private static final int COLS = 6, ROWS = 7, STEP = 19, X = Reading.LEFT + 2, TOP = 67;
    /** What is in so many names that it says nothing. */
    private static final Set<String> COMMON = Set.of("block", "of", "the");

    /** Asked for with the key of the tool, so there is no other leaf to go back to. */
    final boolean straight;
    private final boolean palette;
    /** For the seed it is plants. */
    private final boolean plants = ClientBook.page() == runo.book.Page.SEED;
    /** The line of the bill: loose, or an item. */
    private boolean loose;
    private Item line;
    /** Which of the blocks of that line, when there are more: grass is on the line of dirt. */
    private Block from = Blocks.AIR;
    private Map<Block, Integer> there = Map.of();
    private long thereAt = -1;
    private double gone = -1;

    private final List<Block> all = plants ? runo.core.Plants.all() : Choice.all();
    private final Map<Item, Integer> bag = new HashMap<>();
    private List<Block> found = List.of();
    @Nullable private String asked;
    private int scroll;

    private Choosing(boolean palette, boolean straight, boolean loose, Item line) {
        this.palette = palette;
        this.straight = straight;
        this.loose = loose;
        this.line = line;
    }

    static Choosing palette(boolean straight) {
        return new Choosing(true, straight, false, Items.AIR);
    }

    /** Null for what is not a block that could be another, such as the water of a river. */
    @Nullable
    static Choosing of(ItemStack line) {
        return line.isEmpty() || Block.byItem(line.getItem()) != Blocks.AIR ? new Choosing(false, false, line.isEmpty(), line.getItem()) : null;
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
        if (palette || thereAt == ClientBook.changedAt) return;
        thereAt = ClientBook.changedAt;
        var count = new HashMap<Block, Integer>();
        var lines = new HashMap<BlockState, Item>();
        int slot = ClientBook.bills == null ? -1 : ClientBook.bills.slot();
        if (slot >= 0) {
            var map = ClientBook.drafts[slot].map;
            for (var e : map.cells.long2ObjectEntrySet()) {
                var s = e.getValue();
                if (s.isAir() || map.loose.contains(e.getLongKey()) != loose || !loose && lines.computeIfAbsent(s, Bill::line) != line) continue;
                count.merge(loose ? Blocks.AIR : s.getBlock(), 1, Integer::sum);
            }
        }
        there = new LinkedHashMap<>();
        count.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue().reversed()).forEach(e -> there.put(e.getKey(), e.getValue()));
        gone = !there.isEmpty() ? -1 : gone < 0 ? Light.time() : gone;
        if (!there.containsKey(from) && !there.isEmpty()) take(there.keySet().iterator().next());
    }

    private void take(Block b) {
        from = b;
        asked = null;
        scroll = 0;
    }

    private static Set<String> words(Block b) {
        var w = new java.util.HashSet<>(List.of(BuiltInRegistries.BLOCK.getKey(b).getPath().split("_")));
        w.removeAll(COMMON);
        return w;
    }

    /** First what is carried, then what goes by a similar name, and then everything else. */
    private void search(String text) {
        text = text.trim().toLowerCase(Locale.ROOT);
        if (text.equals(asked)) return;
        asked = text;
        scroll = 0;
        found = search(all, b -> {
            var s = b.defaultBlockState();
            return palette ? plants ? runo.core.Plants.isPlant(s) : Terrain.isGround(s) : b != from && (loose || Choice.fits(s, from.defaultBlockState()));
        }, text, from, bag);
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
        search(box.getValue());
        int x0 = on.getGuiLeft() + X, y0 = on.getGuiTop();
        var font = Minecraft.getInstance().font;
        on.head(g, palette ? tr(plants ? "screen.plants" : "screen.palette") : tr("screen.choose", loose ? Hud.called(ItemStack.EMPTY) : from.getName()), Reading.LEFT, 12, "paint.1", mx, my);
        int i = 0;
        if (palette) for (; i < Mix.KINDS; i++) {
            var pal = Mix.kinds(mix());
            place(g, x0 + i * STEP, y0 + 28, false);
            if (i >= pal.size()) continue;
            part(g, pal.get(i), x0 + i * STEP, y0 + 28);
            if (over(on, i, 28, mx, my)) on.tip(told(pal.get(i), true));
        }
        else for (var e : there.entrySet()) {
            if (i == COLS) break;
            place(g, x0 + i * STEP, y0 + 28, e.getKey() == from);
            Hud.item(g, loose ? ItemStack.EMPTY : new ItemStack(e.getKey()), x0 + i * STEP, y0 + 28);
            tiny(g, Hud.number(e.getValue()), x0 + i * STEP + 17, y0 + 41);
            if (over(on, i, 28, mx, my)) on.tip(List.of(loose ? Hud.called(ItemStack.EMPTY) : e.getKey().getName(), Component.literal("× " + Words.number(e.getValue())).withStyle(net.minecraft.ChatFormatting.GRAY)));
            i++;
        }
        int rows = (found.size() + COLS - 1) / COLS;
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows - ROWS));
        for (int n = scroll * COLS; n < Math.min(found.size(), (scroll + ROWS) * COLS); n++) {
            var b = found.get(n);
            int c = n % COLS, y = TOP + (n / COLS - scroll) * STEP;
            boolean hot = over(on, c, y, mx, my), in = palette && mix().stream().anyMatch(s -> s.is(b));
            if (hot || in) place(g, x0 + c * STEP, y0 + y, true);
            g.renderItem(new ItemStack(b), x0 + c * STEP, y0 + y);
            int own = bag.getOrDefault(b.asItem(), 0);
            if (own > 0) tiny(g, Hud.number(own), x0 + c * STEP + 17, y0 + y + 13);
            if (!hot) continue;
            var tip = new ArrayList<Component>(List.of(b.getName()));
            if (own > 0) tip.add(tr("screen.bill.bag").copy().append(": " + Words.number(own)).withStyle(net.minecraft.ChatFormatting.GRAY));
            on.tip(tip);
        }
        if (found.isEmpty()) g.drawString(font, tr("screen.choose.none"), x0, y0 + TOP + 4, Reading.FAINT, false);
        if (rows > ROWS) { // how far down it is
            int high = ROWS * STEP - 3, bar = Math.max(8, high * ROWS / rows), at = (high - bar) * scroll / (rows - ROWS);
            g.fill(x0 + COLS * STEP, y0 + TOP, x0 + COLS * STEP + 2, y0 + TOP + high, 0x308E2A22);
            g.fill(x0 + COLS * STEP, y0 + TOP + at, x0 + COLS * STEP + 2, y0 + TOP + at + bar, 0xFF8E2A22);
        }
    }

    static void place(GuiGraphics g, int x, int y, boolean on) {
        g.fill(x - 1, y - 1, x + 17, y + 17, on ? 0xFFB5661A : 0x40704A2C);
        g.fill(x, y, x + 16, y + 16, on ? 0xFFF6E2A8 : 0x30FFF3C4);
    }

    static void tiny(GuiGraphics g, String s, int right, int y) {
        var f = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(right - f.width(s) * 0.6f, y, 200);
        g.pose().scale(0.6f, 0.6f, 1);
        g.drawString(f, s, 0, 0, 0xFFFFFFFF, true);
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

    /** Whether the click was for something here. */
    boolean click(BookScreen on, double mx, double my) {
        for (int c = 0; c < COLS; c++) {
            if (over(on, c, 28, mx, my)) {
                if (palette) {
                    var pal = Mix.kinds(mix());
                    if (c >= pal.size()) return false;
                    Net.toServer(new ToServer.Pick(pal.get(c)));
                    return true;
                }
                if (c >= there.size()) return false;
                take(there.keySet().stream().skip(c).findFirst().orElse(from));
                return true;
            }
            for (int r = 0; r < ROWS; r++) {
                int n = (scroll + r) * COLS + c;
                if (n >= found.size() || !over(on, c, TOP + r * STEP, mx, my)) continue;
                choose(found.get(n));
                return true;
            }
        }
        return false;
    }

    private void choose(Block b) {
        var to = b.defaultBlockState();
        if (palette) {
            var had = mix().stream().filter(s -> s.is(b)).findFirst().orElse(null);
            Net.toServer(new ToServer.Pick(had == null ? to : had));
            return;
        }
        if (there.isEmpty()) return;
        Net.toServer(new ToServer.Swap(loose, from, to));
        // The leaf goes along with them: another one can be tried right away.
        loose = false;
        line = Bill.line(to);
        thereAt = -1;
        there = Map.of();
        gone = Light.time();
        from = b;
        asked = null;
    }

    void scroll(int by) {
        scroll = Math.max(0, scroll + by);
    }
}
