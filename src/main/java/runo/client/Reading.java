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
import java.util.List;

/** Something to read, laid out on the leaves of a book: words, steps, recipes, and lines that lead somewhere. Two leaves are seen at once. */
final class Reading {
    static final int INK = 0xFF3A2417, FAINT = 0xFF8A6A45, RUST = 0xFF8E2A22, LEAF = 0xFF3F6B2A;
    static final int LEFT = 14, RIGHT = 157, WIDE = 117, TALL = 226, SLOT = 18;
    private static final int TOP = 14, FULL = TALL - 42;

    /** One line of a leaf: some of these, and how much room they take. */
    private record Row(int high, int color, int inset, @Nullable FormattedCharSequence text, @Nullable FormattedCharSequence more, @Nullable String before, List<ItemStack> items, @Nullable CraftingRecipe recipe, boolean ruled, boolean done, boolean goes, @Nullable Runnable go) {}

    private final Font font = Minecraft.getInstance().font;
    private final List<List<Row>> leaves = new ArrayList<>();
    private int used;
    /** What is taken off the room between paragraphs. */
    private int tight;
    /** The two leaves that are open. */
    int spread;

    Reading(int spread) {
        this.spread = spread;
    }

    // ---- writing

    /** Goes on, on a new leaf. */
    Reading leaf() {
        leaves.add(new ArrayList<>());
        used = 0;
        return this;
    }

    /** Goes on, on the next leaf that is to the left, and closer together if that spares turning one for the last few lines. */
    void chapter(Runnable write) {
        if (leaves.size() % 2 == 1) leaf();
        int from = leaves.size();
        for (int by : new int[]{0, 3, 0}) {
            leaves.subList(from, leaves.size()).clear();
            tight = by;
            leaf();
            write.run();
            if (leaves.size() <= from + 2) break;
        }
        tight = 0;
    }

    /** Which leaf is being written. */
    int at() {
        return leaves.size() - 1;
    }

    private void put(Row r) {
        if (leaves.isEmpty() || used + Math.min(r.high, 10) > FULL || r.high > 20 && used + r.high > FULL + 6) leaf();
        leaves.get(at()).add(r);
        used += r.high;
    }

    private void lines(Component c, int color, int inset, int gap, @Nullable String before, boolean ruled, @Nullable Runnable go) {
        for (var part : split(c)) {
            var all = font.split(part, WIDE - inset);
            // A title alone at the foot of a leaf belongs to the next one.
            if (ruled && used + 10 * all.size() + 24 > FULL) leaf();
            for (int i = 0; i < all.size(); i++) {
                boolean last = i == all.size() - 1;
                put(new Row(last ? 10 + Math.max(0, gap - tight) : 10, color, inset, all.get(i), null, i == 0 ? before : null, List.of(), null, ruled && last, false, false, go));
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
        lines(c, RUST, 0, 2, null, false, null);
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

    /** A key and, under it, what it is for. */
    Reading key(Component key, Component what) {
        if (used + 22 > FULL) leaf();
        lines(key, RUST, 0, 0, null, false, null);
        lines(what, INK, 8, 3, null, false, null);
        return this;
    }

    Reading items(List<ItemStack> all) {
        for (int i = 0; i < all.size(); i += 6) put(new Row(22, 0, 0, null, null, null, all.subList(i, Math.min(all.size(), i + 6)), null, false, false, false, null));
        return this;
    }

    /** How to make something, as this world makes it. */
    Reading recipe(ResourceLocation item) {
        var r = find(item);
        if (r == null) return text(Component.translatable("runo.screen.guide.norecipe"), FAINT, 6);
        put(new Row(rows(r) * SLOT + 8, 0, 0, null, null, null, List.of(), r, false, false, false, null));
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

    /** A line that leads somewhere, with a small picture in front of it. */
    Reading link(@Nullable ItemStack icon, Component c, int color, int high, boolean done, @Nullable Runnable go) {
        int inset = icon == null ? 0 : high > 16 ? 21 : 13;
        int room = WIDE - inset - (done ? 10 : 0);
        var line = high > 16 ? font.split(c, room) : List.of(c.getVisualOrderText());
        put(new Row(high, color, inset, line.get(0), line.size() > 1 ? line.get(1) : null, null, icon == null ? List.of() : List.of(icon), null, false, done, true, go));
        return this;
    }

    /** What to read after this, where there is room for it: the arrow leads there too. */
    Reading next(Component c, Runnable go) {
        if (used + 14 + 10 * font.split(c, WIDE).size() > FULL + 10) {
            if (leaves.size() % 2 == 0) return this;
            leaf();
        }
        gap(4);
        lines(c, RUST, 0, 0, null, false, go);
        return this;
    }

    Reading gap(int high) {
        used += high;
        leaves.get(at()).add(new Row(high, 0, 0, null, null, null, List.of(), null, false, false, false, null));
        return this;
    }

    // ---- being read

    int last() {
        return Math.max(0, (leaves.size() - 1) / 2);
    }

    /** @param ox,oy corner of the open book */
    void draw(GuiGraphics g, Screen screen, int ox, int oy, int mx, int my, boolean index) {
        spread = Mth.clamp(spread, 0, last());
        for (int side = 0; side < 2 && spread * 2 + side < leaves.size(); side++) {
            int n = spread * 2 + side, x = ox + (side == 0 ? LEFT : RIGHT), y = oy + TOP;
            for (var r : leaves.get(n)) {
                row(g, screen, r, x, y, mx, my);
                y += r.high;
            }
            if (index && side == 0 && spread > 0) {
                var c = Component.translatable("runo.screen.guide.index");
                int w = font.width(c), at = x + WIDE / 2 - w / 2;
                boolean over = mx >= at - 3 && mx < at + w + 3 && my >= oy + TALL - 20 && my < oy + TALL - 8;
                g.drawString(font, over ? c.withStyle(net.minecraft.ChatFormatting.UNDERLINE) : c, at, oy + TALL - 18, over ? RUST : FAINT, false);
            } else {
                var no = String.valueOf(n + 1);
                g.drawString(font, no, x + WIDE / 2 - font.width(no) / 2, oy + TALL - 18, FAINT, false);
            }
        }
        if (spread > 0) g.blit(Paper.TEX, ox + LEFT, oy + TALL - 19, 390, 112, 12, 10, 512, 512);
        if (spread < last()) g.blit(Paper.TEX, ox + RIGHT + WIDE - 12, oy + TALL - 19, 403, 112, 12, 10, 512, 512);
    }

    private void row(GuiGraphics g, Screen screen, Row r, int x, int y, int mx, int my) {
        boolean over = r.go != null && mx >= x - 1 && mx < x + WIDE && my >= y - 1 && my < y + r.high - 1;
        if (r.goes) {
            if (over) g.fill(x - 2, y - 2, x + WIDE + 1, y + r.high - 3, 0x208E2A22);
            boolean big = r.high > 16;
            int ty = y + (big ? 4 : 1);
            if (!r.items.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(x, y - (big ? 0 : 0.5f), 0);
                if (!big) g.pose().scale(0.625f, 0.625f, 1);
                g.renderItem(r.items.get(0), 0, 0);
                g.pose().popPose();
            }
            int color = over ? RUST : r.color, wide = font.width(r.text), room = WIDE - r.inset - (r.done ? 10 : 0);
            if (r.more != null) {
                g.drawString(font, r.text, x + r.inset, ty - 5, color, false);
                g.drawString(font, r.more, x + r.inset, ty + 5, color, false);
            } else {
                // The languages with the longest words are written a little smaller.
                float k = Math.min(1, (float) room / wide);
                g.pose().pushPose();
                g.pose().translate(x + r.inset, ty + 4 * (1 - k), 0);
                g.pose().scale(k, k, 1);
                g.drawString(font, r.text, 0, 0, color, false);
                g.pose().popPose();
            }
            if (r.done) tick(g, x + WIDE - 9, ty);
            return;
        }
        if (r.before != null) g.drawString(font, r.before, x, y, RUST, false);
        if (r.text != null) g.drawString(font, r.text, x + r.inset, y, r.color, false);
        if (over && r.text != null) g.fill(x + r.inset, y + 9, x + r.inset + font.width(r.text), y + 10, r.color);
        if (r.ruled) g.fill(x, y + 10, x + WIDE, y + 11, 0x508E2A22);
        for (int i = 0; i < r.items.size(); i++) item(g, screen, r.items.get(i), x + i * 19, y, mx, my);
        if (r.recipe != null) recipe(g, screen, r.recipe, x, y, mx, my);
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
            g.blit(Paper.TEX, sx, sy, 300, 0, SLOT, SLOT, 512, 512);
            var any = i < in.size() ? in.get(i) : Ingredient.EMPTY;
            if (any.getItems().length > 0) item(g, screen, any.getItems()[(int) (Util.getMillis() / 1200 % any.getItems().length)], sx + 1, sy + 1, mx, my);
        }
        int mid = y + (h - 1) * SLOT / 2;
        g.blit(Paper.TEX, x0 + w * SLOT + 6, mid + 4, 403, 112, 12, 10, 512, 512);
        g.blit(Paper.TEX, x0 + w * SLOT + 24, mid, 300, 0, SLOT, SLOT, 512, 512);
        item(g, screen, result(r), x0 + w * SLOT + 25, mid + 1, mx, my);
    }

    private void item(GuiGraphics g, Screen screen, ItemStack s, int x, int y, int mx, int my) {
        g.renderItem(s, x, y);
        g.renderItemDecorations(font, s, x, y);
        if (mx >= x && mx < x + 16 && my >= y && my < y + 16) {
            g.fill(x, y, x + 16, y + 16, 0x40FFFFFF);
            screen.setTooltipForNextRenderPass(Screen.getTooltipFromItem(Minecraft.getInstance(), s).stream().map(Component::getVisualOrderText).toList());
        }
    }

    /** What a click did: nothing, -1 when it turned leaves back, 1 when it did forwards, 2 for anything else. */
    int click(int ox, int oy, double mx, double my, boolean index) {
        boolean foot = my >= oy + TALL - 23 && my < oy + TALL - 5;
        if (foot && mx >= ox + LEFT - 4 && mx < ox + LEFT + 20) return turn(-1);
        if (foot && mx >= ox + RIGHT + WIDE - 20 && mx < ox + RIGHT + WIDE + 4) return turn(1);
        if (foot && index && spread > 0 && mx >= ox + LEFT + 25 && mx < ox + LEFT + WIDE - 10) return go(0);
        for (int side = 0; side < 2 && spread * 2 + side < leaves.size(); side++) {
            int x = ox + (side == 0 ? LEFT : RIGHT), y = oy + TOP;
            for (var r : leaves.get(spread * 2 + side)) {
                if (r.go != null && mx >= x - 1 && mx < x + WIDE && my >= y - 1 && my < y + r.high - 1) {
                    int was = spread;
                    r.go.run();
                    return spread == was ? 2 : spread < was ? -1 : 1;
                }
                y += r.high;
            }
        }
        return 0;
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
