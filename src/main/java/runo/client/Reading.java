package runo.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Something to read, laid out on the leaves of a book: words, steps, recipes, lines that lead somewhere, and lessons to be done right there. Two
 * leaves are seen at once. It writes itself in front of the reader, and lets go of its letters when a leaf is turned.
 */
final class Reading {
    static final int INK = 0xFF3A2417, FAINT = 0xFF8A6A45, RUST = 0xFF8E2A22, LEAF = 0xFF3F6B2A;
    static final int LEFT = 14, RIGHT = 157, WIDE = 117, TALL = 226, SLOT = 18;
    /** Where a leaf begins, how much of it is written on, and how much where there is nothing at its foot. */
    private static final int TOP = 14, FULL = TALL - 42, WHOLE = FULL + 8;

    /** One line of a leaf: some of these, and how much room they take. */
    private record Row(int high, int color, int inset, @Nullable FormattedCharSequence text, @Nullable String before, List<ItemStack> items, @Nullable CraftingRecipe recipe, boolean ruled, boolean done, boolean goes, @Nullable Runnable go, @Nullable String mark, @Nullable String place) {}

    private final Font font = Minecraft.getInstance().font;
    private final List<List<Row>> leaves = new ArrayList<>();
    private int used;
    /** How many lines of a small title are the last of the leaf, with nothing under them yet. */
    private int titled;
    /** What is taken off the room between paragraphs. */
    private int tight;
    private boolean taught;
    /** The two leaves that are open. */
    int spread;

    /** On a line that leads somewhere: here is where to go on; this was already tried in the book, though not yet in the world; and, inside a chapter, that there is more over there. */
    static final String NOW = "now", TRIED = "tried", LEADS = "leads";
    /** Which key the lines being written are about. */
    @Nullable private String keyed;
    /** The name of what is being written, by which it can be found; where each of them is; and the one that somebody came for, and when. */
    @Nullable private String placed, sought;
    private final Map<String, Integer> places = new HashMap<>();
    private double soughtAt;
    /** Where somebody was who only came to read one thing: while it is there, so is the button that leads back to it. */
    @Nullable private Component from;
    private final Pen pen = new Pen();
    /** The leaves that were being shown until now. */
    private int shown = -1;
    /** What was read since the game was opened, which is not written so slowly again. */
    private static final Set<Integer> READ = new HashSet<>();
    private final Map<Integer, Lesson> lessons = new HashMap<>();
    /** What goes at the foot of a leaf instead of its number. */
    private final Map<Integer, Foot> feet = new HashMap<>();

    interface Foot {
        /** @param x middle of the leaf */
        void draw(GuiGraphics g, int x, int y, int mx, int my);

        /** Whether the click was for it. */
        boolean click(int x, int y, double mx, double my);

        /** Whether the wheel was for it. */
        default boolean scroll(int x, int y, double mx, double my, int by) {
            return false;
        }
    }

    Reading(int spread) {
        this.spread = spread;
    }

    // ---- writing

    /** Goes on, on a new leaf. */
    Reading leaf() {
        leaves.add(new ArrayList<>());
        used = titled = 0;
        return this;
    }

    /** There is no room left: goes on, on a new leaf, and a small title that would stay behind alone goes along. */
    private void turn() {
        int n = titled;
        var was = leaves.isEmpty() ? List.<Row>of() : leaves.get(at());
        leaf();
        if (n == 0 || n >= was.size()) return;
        var along = was.subList(was.size() - n, was.size());
        for (var r : along) {
            leaves.get(at()).add(r);
            used += r.high;
            if (r.place != null) places.put(r.place, at());
        }
        along.clear();
    }

    /**
     * Goes on, on the next leaf that is to the left, and closer together if that spares turning one for the last few lines.
     *
     * @param taught the leaf to the right of the first will be a {@link #lesson}
     */
    void chapter(boolean taught, Runnable write) {
        if (leaves.size() % 2 == 1) leaf();
        int from = leaves.size(), loose = 0;
        this.taught = taught;
        for (int by : new int[]{0, 3, 0}) {
            leaves.subList(from, leaves.size()).clear();
            tight = by;
            leaf();
            write.run();
            int turns = (leaves.size() - from + (taught ? 2 : 1)) / 2;
            if (turns == 1 || by == 3 && turns < loose) break;
            loose = turns;
        }
        tight = 0;
        this.taught = false;
    }

    /** Puts a lesson on the right leaf of the first two of the chapter that begins on that leaf; the words go on around it. */
    void lesson(int from, Lesson l) {
        leaves.add(Math.min(from + 1, leaves.size()), new ArrayList<>());
        places.replaceAll((name, leaf) -> leaf > from ? leaf + 1 : leaf);
        lessons.put(from + 1, l);
    }

    /** What is written next is to be found by that name. */
    Reading place(@Nullable String name) {
        placed = name;
        return this;
    }

    /** Opens the leaves where that is said, and lights it for whoever came to read it. */
    void find(String name) {
        var leaf = places.get(name);
        if (leaf == null) runo.Runo.LOG.warn("The guide does not say anything called {}", name);
        else {
            go(leaf / 2);
            sought = name;
            soughtAt = Light.time();
        }
    }

    /** Says how to go back to where the reader came from, or, with nothing, that they are here to stay. */
    void from(@Nullable Component where) {
        from = where;
        if (where == null) sought = null;
    }

    private static Component back() {
        return Component.translatable("runo.screen.guide.back");
    }

    private boolean overBack(int ox, int oy, double mx, double my) {
        int half = font.width(back()) / 2 + 13, mid = ox + LEFT + WIDE / 2;
        return from != null && mx >= mid - half && mx < mid + half && my >= oy + TALL - 24 && my < oy + TALL - 7;
    }

    /** A seal of wax at the foot of the left leaf, the same on every leaf that is turned to. */
    private void back(GuiGraphics g, Screen screen, int ox, int oy, int mx, int my) {
        var c = back();
        boolean over = overBack(ox, oy, mx, my);
        int w = font.width(c), half = w / 2 + 13, mid = ox + LEFT + WIDE / 2, y = oy + TALL - 23;
        Pen.mark(g, mid, y + 7.5f, half + 9, 15, 0, Light.DOT, Light.fade(Pen.EMBER, over ? 0.75f : 0.3f + 0.25f * Light.pulse(3, 0)));
        Pen.flush(g);
        g.fill(mid - half + 1, y, mid + half - 1, y + 15, 0xFF5E1A16);
        g.fill(mid - half, y + 1, mid + half, y + 14, 0xFF5E1A16);
        g.fill(mid - half + 1, y + 1, mid + half - 1, y + 14, over ? 0xFFB23A2E : RUST);
        g.fill(mid - half + 1, y + 1, mid + half - 1, y + 2, over ? 0xFFE0705A : 0xFFB5483B);
        int ax = mid - half + 5, ay = y + 7;
        for (int i = 0; i < 4; i++) g.fill(ax + i, ay - i, ax + i + 1, ay + i + 1, 0xFFFFE6A0);
        g.fill(ax + 4, ay, ax + 9, ay + 1, 0xFFFFE6A0);
        g.drawString(font, c, mid - half + 18, y + 4, 0xFFFFE6A0, false);
        if (over) screen.setTooltipForNextRenderPass(List.of(from.getVisualOrderText()));
    }

    void foot(int leaf, Foot f) {
        feet.put(leaf, f);
    }

    @Nullable
    Lesson lesson() {
        return lessons.get(spread * 2 + 1);
    }

    int leaves() {
        return leaves.size();
    }

    /** Which leaf is being written. */
    int at() {
        return leaves.size() - 1;
    }

    private void put(Row r) {
        put(r, FULL);
    }

    private void put(Row r, int full) {
        if (leaves.isEmpty() || used + Math.min(r.high, 10) > full || r.high > 20 && used + r.high > full + 6) turn();
        leaves.get(at()).add(r);
        used += r.high;
        titled = 0;
    }

    private void lines(Component c, int color, int inset, int gap, @Nullable String before, boolean ruled, @Nullable Runnable go) {
        boolean begins = true;
        for (var part : split(c)) {
            var all = font.split(part, WIDE - inset);
            // A title alone at the foot of a leaf belongs to the next one.
            if (ruled && used + 10 * all.size() + 24 > FULL) leaf();
            // Beside a lesson, what is said is not left half way.
            if (taught && used + 10 * all.size() > FULL && 20 * all.size() < FULL) turn();
            for (int i = 0; i < all.size(); i++) {
                boolean last = i == all.size() - 1;
                put(new Row(last ? 10 + Math.max(0, gap - tight) : 10, color, inset, all.get(i), i == 0 ? before : null, List.of(), null, ruled && last, false, false, go, keyed, placed), last && i > 0 ? FULL + 4 : FULL); // the last few words do not turn a leaf by themselves
                if (begins && placed != null) places.put(placed, at());
                begins = false;
            }
        }
    }

    /** Lines of their own stay so. */
    private static List<Component> split(Component c) {
        return c.getString().indexOf('\n') < 0 ? List.of(c) : Arrays.stream(c.getString().split("\n")).<Component>map(Component::literal).toList();
    }

    Reading title(Component c) {
        lines(c, RUST, 0, 8, null, true, null);
        return this;
    }

    Reading head(Component c) {
        if (used > 0) used += 2;
        if (used + 30 > FULL) leaf();
        int row = leaves.isEmpty() ? 0 : leaves.get(at()).size();
        lines(c, RUST, 0, 2, null, false, null);
        titled = font.split(c, WIDE).size();
        return this;
    }

    Reading text(Component c, int color, int gap) {
        lines(c, color, 0, gap, null, false, null);
        return this;
    }

    Reading step(int n, Component c) {
        lines(c, INK, 11, 5, n + ".", false, null);
        return this;
    }

    /** A key and, under it, what it is for. Both light up while it is pressed. */
    Reading key(String name, Component key, Component what, boolean last) {
        if (used + 22 > FULL) leaf();
        keyed = name;
        lines(key, RUST, 0, 0, null, false, null);
        lines(what, INK, 8, last ? 10 : 3, null, false, null);
        keyed = null;
        return this;
    }

    Reading items(List<ItemStack> all) {
        for (int i = 0; i < all.size(); i += 6) put(new Row(22, 0, 0, null, null, all.subList(i, Math.min(all.size(), i + 6)), null, false, false, false, null, null, null));
        return this;
    }

    /** On the line that is not of words, but a small picture that moves. */
    private static final String SECTION = "section";

    /** A hill that is hollow inside, cut through. */
    Reading section() {
        put(new Row(Section.HIGH + 4, 0, 0, null, null, List.of(), null, false, false, false, null, SECTION, null));
        return this;
    }

    /** How to make something, as this world makes it. */
    Reading recipe(ResourceLocation item) {
        var r = find(item);
        if (r == null) return text(Component.translatable("runo.screen.guide.norecipe"), FAINT, 6);
        put(new Row(rows(r) * SLOT + 8, 0, 0, null, null, List.of(), r, false, false, false, null, null, null));
        return this;
    }

    @Nullable
    private static CraftingRecipe find(ResourceLocation item) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        var all = level.getRecipeManager();
        if (all.byKey(item).orElse(null) instanceof CraftingRecipe c) return c;
        for (var c : all.getAllRecipesFor(RecipeType.CRAFTING)) if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(result(c).getItem()).equals(item)) return c;
        return null;
    }

    private static ItemStack result(CraftingRecipe r) {
        var level = Minecraft.getInstance().level;
        return r.getResultItem(level == null ? RegistryAccess.EMPTY : level.registryAccess());
    }

    /** A line that leads somewhere. */
    Reading link(Component c, int color, int high, boolean done, @Nullable Runnable go) {
        put(new Row(high, color, 0, c.getVisualOrderText(), null, List.of(), null, false, done, true, go, null, null));
        return this;
    }

    private static Row pictured(@Nullable String name, ItemStack icon, Component c, int color, int high, boolean done, @Nullable String mark, Runnable go) {
        return new Row(high, color, picture(high) + 3, c.getVisualOrderText(), null, List.of(icon), null, false, done, true, go, mark, name);
    }

    /** How large the picture before a line that high is. */
    private static int picture(int high) {
        return high < 12 ? 10 : 12;
    }

    /** The name of some lines of the contents, which stand closer together than anything else: all of them have to be seen at once. */
    Reading group(Component c, int over) {
        if (over > 0) gap(over);
        put(new Row(14, RUST, 0, c.getVisualOrderText(), null, List.of(), null, true, false, false, null, null, null), WHOLE);
        return this;
    }

    /** A line of the contents, with a small picture in front of it. The name is that of where it leads to. */
    Reading entry(String name, ItemStack icon, Component c, int high, boolean done, @Nullable String mark, Runnable go) {
        put(pictured(name, icon, c, INK, high, done, mark, go), WHOLE);
        return this;
    }

    /** What is said over lines that lead to other chapters. It does not stay on another leaf than the first of them. */
    Reading above(Component c) {
        lines(c, INK, 0, 2, null, false, null);
        titled = font.split(c, WIDE).size();
        return this;
    }

    /** One of those lines. */
    Reading lead(ItemStack icon, Component c, Runnable go) {
        put(pictured(null, icon, c, RUST, 11, false, LEADS, go));
        return this;
    }

    /** What to read after this, where there is room for it: the arrow leads there too. */
    Reading next(Component c, Runnable go) {
        if (used + 14 + 10 * font.split(c, WIDE).size() > FULL + 10) {
            if ((leaves.size() + (taught ? 1 : 0)) % 2 == 0) return this;
            leaf();
        }
        gap(4);
        lines(c, RUST, 0, 0, null, false, go);
        return this;
    }

    Reading gap(int high) {
        used += high;
        leaves.get(at()).add(new Row(high, 0, 0, null, null, List.of(), null, false, false, false, null, null, null));
        return this;
    }

    // ---- being read

    int last() {
        return Math.max(0, (leaves.size() - 1) / 2);
    }

    /** @param ox,oy corner of the open book */
    void draw(GuiGraphics g, Screen screen, int ox, int oy, int mx, int my, boolean index) {
        spread = Mth.clamp(spread, 0, last());
        if (spread != shown) {
            boolean turned = shown >= 0;
            if (turned) loose(g, screen, ox, oy, Integer.compare(spread, shown));
            shown = spread;
            pen.start(READ.contains(what()), turned ? 0.42f : 0.15f);
            var l = lesson();
            if (l != null) l.opened(turned ? 0.6f : 0.35f);
        }
        pen.begin(g);
        rows(g, screen, ox, oy, mx, my);
        g.flush();
        pen.end();
        if (pen.finished()) READ.add(what());
        for (int side = 0; side < 2 && spread * 2 + side < leaves.size(); side++) {
            int n = spread * 2 + side, x = ox + (side == 0 ? LEFT : RIGHT);
            var foot = feet.get(n);
            if (side == 0 && from != null) back(g, screen, ox, oy, mx, my);
            else if (foot != null) foot.draw(g, x + WIDE / 2, oy + TALL - 18, mx, my);
            else if (index && side == 0 && spread > 0) {
                var c = Component.translatable("runo.screen.guide.index");
                int w = font.width(c), at = x + WIDE / 2 - w / 2;
                boolean over = mx >= at - 3 && mx < at + w + 3 && my >= oy + TALL - 20 && my < oy + TALL - 8;
                g.drawString(font, over ? c.withStyle(net.minecraft.ChatFormatting.UNDERLINE) : c, at, oy + TALL - 18, over ? RUST : FAINT, false);
            } else if (!index || spread > 0) { // the contents go down to there
                var no = String.valueOf(n + 1);
                g.drawString(font, no, x + WIDE / 2 - font.width(no) / 2, oy + TALL - 18, FAINT, false);
            }
        }
        if (spread > 0) g.blit(Paper.TEX, ox + LEFT, oy + TALL - 19, 390, 112, 12, 10, 512, 512);
        if (spread < last()) g.blit(Paper.TEX, ox + RIGHT + WIDE - 12, oy + TALL - 19, 403, 112, 12, 10, 512, 512);
        var l = lesson();
        if (l != null) l.draw(g, ox + RIGHT, oy + TOP, mx, my);
        else if (leaves.size() <= spread * 2 + 1) blank(g, ox + RIGHT + WIDE / 2f, oy + TALL / 2f);
    }

    private void rows(GuiGraphics g, Screen screen, int ox, int oy, int mx, int my) {
        for (int side = 0; side < 2 && shown * 2 + side < leaves.size(); side++) {
            int x = ox + (side == 0 ? LEFT : RIGHT), y = oy + TOP;
            for (var r : leaves.get(shown * 2 + side)) {
                row(g, screen, r, x, y, mx, my);
                y += r.high;
            }
        }
    }

    /** The letters of the leaves that are open come off the paper: these are being turned, or the book is, to something else. */
    void loose(GuiGraphics g, Screen screen, int ox, int oy, int way) {
        if (shown >= 0) pen.loose(way, () -> rows(g, screen, ox, oy, -1, -1));
        shown = -1;
    }

    /** What is written on them, so that it is known again. */
    private int what() {
        int h = 7;
        for (int n = shown * 2; n < Math.min(leaves.size(), shown * 2 + 2); n++)
            for (var r : leaves.get(n)) {
                if (r.text == null) continue;
                int[] all = {h};
                r.text.accept((i, style, code) -> {
                    all[0] = all[0] * 31 + code;
                    return true;
                });
                h = all[0];
            }
        return h;
    }

    /** A leaf with nothing on it still has the circle of the Runo, very faint. */
    private static void blank(GuiGraphics g, float x, float y) {
        float t = (float) (Light.time() % 1000) * 0.12f;
        for (int i = 0; i < 12; i++) {
            float a = i * Mth.TWO_PI / 12 + t;
            Pen.mark(g, x + Mth.cos(a) * 44, y + Mth.sin(a) * 44, 8, 0, Light.GLYPH + i, Light.fade(FAINT, 0.28f + 0.14f * Light.pulse(1.6, i * 0.7)));
        }
        Pen.mark(g, x, y, 28, 0, Light.RING, Light.fade(FAINT, 0.25f));
        Pen.mark(g, x, y, 17, -t * 2, Light.GEM, Light.fade(FAINT, 0.35f));
        Pen.flush(g);
    }

    private void row(GuiGraphics g, Screen screen, Row r, int x, int y, int mx, int my) {
        boolean over = r.go != null && mx >= x - 1 && mx < x + WIDE && my >= y - 1 && my < y + r.high - 1;
        if (r.goes) {
            int ty = y + (r.items.isEmpty() || r.high < 12 ? 1 : 2), low = y + Math.min(r.high, 13) - 1;
            if (over) g.fill(x - 2, y - 1, x + WIDE + 1, low, 0x208E2A22);
            else if (NOW.equals(r.mark) && !pen.picking()) g.fill(x - 2, y - 1, x + WIDE + 1, low, Light.fade(Pen.EMBER, 0.12f + 0.2f * Light.pulse(3, 0)));
            if (!r.items.isEmpty()) {
                float half = picture(r.high) / 2f, k = pen.thing(3) * half / 8;
                if (k > 0.02f) {
                    g.pose().pushPose();
                    g.pose().translate(x + half, y - 0.5f + half, 0);
                    g.pose().scale(k, k, 1);
                    g.renderItem(r.items.get(0), -8, -8);
                    g.pose().popPose();
                }
            }
            int color = over || NOW.equals(r.mark) ? RUST : r.color, wide = font.width(r.text), room = WIDE - r.inset - (r.done || r.mark != null ? 10 : 0);
            // The languages with the longest words are written a little smaller.
            float k = pen.picking() ? 1 : Math.min(1, (float) room / wide);
            g.pose().pushPose();
            g.pose().translate((x + r.inset) * (1 - k), (ty + 4) * (1 - k), 0);
            g.pose().scale(k, k, 1);
            pen.text(r.text, x + r.inset, ty, color);
            g.flush();
            g.pose().popPose();
            if (r.done && pen.thing(3) > 0.5f) tick(g, x + WIDE - 9, ty);
            else if (r.mark != null && !pen.picking()) {
                boolean tried = TRIED.equals(r.mark), now = NOW.equals(r.mark);
                Pen.mark(g, x + WIDE - 5 + (now || over && !tried ? 1.5f * Light.pulse(4, 0) : 0), ty + 4, now ? 6 : 4.5f, tried ? 0 : Mth.HALF_PI, tried ? Light.GEM : Light.ARROW, Light.fade(tried || now ? Pen.AMBER : RUST, pen.thing(3) * (tried || now || over ? 1 : 0.6f)));
                Pen.flush(g);
            }
            return;
        }
        if (r.mark != null && !pen.picking()) {
            float lit = Lesson.pressed(r.mark);
            if (lit > 0) g.fill(x - 3, y - 1, x + WIDE + 2, y + r.high - 1, Light.fade(Pen.EMBER, 0.45f * lit));
        }
        if (r.place != null && r.place.equals(sought) && !pen.picking()) {
            float t = (float) (Light.time() - soughtAt), lit = Mth.clamp((t - 0.5f) * 2, 0, 1) * Mth.clamp((7 - t) / 1.5f, 0, 1);
            if (lit > 0) g.fill(x - 3, y - 1, x + WIDE + 2, y + Math.min(r.high, 10) - 1, Light.fade(Pen.EMBER, lit * (0.24f + 0.16f * Light.pulse(3, 0))));
        }
        if (r.before != null) pen.text(r.before, x, y, RUST);
        if (r.text != null) pen.text(r.text, x + r.inset, y, r.color);
        if (over && r.text != null) g.fill(x + r.inset, y + 9, x + r.inset + font.width(r.text), y + 10, r.color);
        if (r.ruled) {
            float k = pen.thing(6);
            if (k > 0) g.fill(x, y + 10, x + (int) (WIDE * k), y + 11, 0x508E2A22);
        }
        for (int i = 0; i < r.items.size(); i++) item(g, screen, r.items.get(i), x + i * 19, y, mx, my);
        if (r.recipe != null) recipe(g, screen, r.recipe, x, y, mx, my);
        if (SECTION.equals(r.mark)) Section.draw(g, x, y, WIDE, pen.thing(4));
    }

    /** What is done is done. */
    private static void tick(GuiGraphics g, int x, int y) {
        for (int i = 0; i < 8; i++) {
            int h = i < 3 ? 3 + i : 8 - i;
            g.fill(x + i, y + h, x + i + 1, y + h + 2, LEAF);
        }
    }

    private static int columns(CraftingRecipe r) {
        int n = r.getIngredients().size();
        return r instanceof ShapedRecipe s ? s.getWidth() : n <= 3 ? n : n == 4 ? 2 : 3;
    }

    private static int rows(CraftingRecipe r) {
        return Math.max(1, (r.getIngredients().size() + columns(r) - 1) / Math.max(1, columns(r)));
    }

    private void recipe(GuiGraphics g, Screen screen, CraftingRecipe r, int x, int y, int mx, int my) {
        int w = columns(r), h = rows(r), x0 = x + (WIDE - w * SLOT - 42) / 2;
        var in = r.getIngredients();
        for (int i = 0; i < w * h; i++) {
            int sx = x0 + i % w * SLOT, sy = y + i / w * SLOT;
            if (!slot(g, sx, sy)) continue;
            var any = i < in.size() ? in.get(i) : Ingredient.EMPTY;
            if (any.getItems().length > 0) item(g, screen, any.getItems()[(int) (Util.getMillis() / 1200 % any.getItems().length)], sx + 1, sy + 1, mx, my);
        }
        int mid = y + (h - 1) * SLOT / 2;
        if (pen.thing(4) > 0.5f) g.blit(Paper.TEX, x0 + w * SLOT + 6, mid + 4, 403, 112, 12, 10, 512, 512);
        if (slot(g, x0 + w * SLOT + 24, mid)) item(g, screen, result(r), x0 + w * SLOT + 25, mid + 1, mx, my);
    }

    /** Whether there already is one. */
    private boolean slot(GuiGraphics g, int x, int y) {
        float k = pen.thing(2);
        if (k <= 0.02f) return false;
        g.setColor(1, 1, 1, k);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(Paper.TEX, x, y, 300, 0, SLOT, SLOT, 512, 512);
        g.setColor(1, 1, 1, 1);
        return true;
    }

    /** Each comes down onto the paper from a little higher. */
    private void item(GuiGraphics g, Screen screen, ItemStack s, int x, int y, int mx, int my) {
        float k = pen.thing(4);
        if (k <= 0.02f) return;
        if (k < 1) {
            g.pose().pushPose();
            g.pose().translate(x + 8, y + 8 - 9 * (1 - k), 0);
            g.pose().scale(k, k, 1);
            g.renderItem(s, -8, -8);
            g.pose().popPose();
            return;
        }
        g.renderItem(s, x, y);
        g.renderItemDecorations(font, s, x, y);
        if (mx >= x && mx < x + 16 && my >= y && my < y + 16) {
            g.fill(x, y, x + 16, y + 16, 0x40FFFFFF);
            screen.setTooltipForNextRenderPass(Screen.getTooltipFromItem(Minecraft.getInstance(), s).stream().map(Component::getVisualOrderText).toList());
        }
    }

    /** What a click did: nothing, -1 when it turned leaves back, 1 when it did forwards, 2 for a line that did something else, 3 for a lesson, 4 for the way back. */
    int click(int ox, int oy, double mx, double my, int button, boolean index) {
        int was = spread;
        if (overBack(ox, oy, mx, my)) return 4;
        var l = lesson();
        if (l != null && l.click(mx, my, button)) return spread == was ? 3 : Integer.compare(spread, was);
        boolean foot = my >= oy + TALL - 23 && my < oy + TALL - 5;
        if (foot && mx >= ox + LEFT - 4 && mx < ox + LEFT + 20) return turn(-1);
        if (foot && mx >= ox + RIGHT + WIDE - 20 && mx < ox + RIGHT + WIDE + 4) return turn(1);
        if (foot && index && spread > 0 && mx >= ox + LEFT + 25 && mx < ox + LEFT + WIDE - 10) return go(0);
        for (int side = 0; side < 2 && spread * 2 + side < leaves.size(); side++) {
            int x = ox + (side == 0 ? LEFT : RIGHT), y = oy + TOP;
            for (var r : leaves.get(spread * 2 + side)) {
                if (r.go != null && mx >= x - 1 && mx < x + WIDE && my >= y - 1 && my < y + r.high - 1) {
                    r.go.run();
                    return spread == was ? 2 : Integer.compare(spread, was);
                }
                y += r.high;
            }
            var under = feet.get(spread * 2 + side);
            if (under != null && under.click(x + WIDE / 2, oy + TALL - 18, mx, my)) return spread == was ? 3 : Integer.compare(spread, was);
        }
        pen.finish(); // whoever is in a hurry only has to touch the paper
        return 0;
    }

    void let() {
        var l = lesson();
        if (l != null) l.let();
    }

    /** Whether the wheel was for the lesson, or for what is at the foot of a leaf. */
    boolean scroll(int ox, int oy, double mx, double my, int by) {
        Lesson.wheeled();
        var l = lesson();
        if (l != null && l.scroll(by)) return true;
        for (int side = 0; side < 2; side++) {
            var foot = feet.get(spread * 2 + side);
            if (foot != null && foot.scroll(ox + (side == 0 ? LEFT : RIGHT) + WIDE / 2, oy + TALL - 18, mx, my, by)) return true;
        }
        return false;
    }

    /** Whether the key was for what is being read: a lesson, or the table that lights up under whatever is pressed. */
    boolean typed(int key, int scan) {
        var l = lesson();
        if (l != null && l.typed(key, scan)) return true;
        return Keys.BOOK.matches(key, scan) && table();
    }

    /** Whether what is being read asks for keys and buttons to be tried on it: a lesson with the pointer on it, or the table of keys. */
    boolean wants() {
        var l = lesson();
        return l != null && l.inside || table();
    }

    private boolean table() {
        for (int n = spread * 2; n < Math.min(leaves.size(), spread * 2 + 2); n++) for (var r : leaves.get(n)) if (r.mark != null && !r.goes) return true;
        return false;
    }

    int turn(int by) {
        return go(spread + by);
    }

    int go(int to) {
        int was = spread;
        spread = Mth.clamp(to, 0, last());
        return Integer.compare(spread, was);
    }
}
