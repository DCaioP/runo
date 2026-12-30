package runo.client;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import runo.Runo;
import runo.core.Choice;
import runo.core.Family;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/**
 * On the leaf where a block is changed, the other shapes of its material that are in the drawing. They go along with it, unless somebody says no. With the pointer over a block
 * on offer each of them is already what it would become, and what has nothing like it there stays, and is faint.
 */
final class Kin {
    /** How much lower everything under the strip is. */
    static final int HIGH = 21;
    private static final int TOP = 47, TALL = 22, ROOM = 8, STEP = 14;
    /** Whether they go along: whoever says no once is not asked again until the game is closed. */
    private static boolean along = true;
    @Nullable private static volatile CompletableFuture<Family> family;

    /** One of them: how many there are, and what it is seen as, and was until just now. */
    private static final class One {
        final Block own;
        final int many;
        Block was, now;
        double at = -10;

        One(Block own, int many) {
            this.own = was = now = own;
            this.many = many;
        }

        void turn(Block to, int place) {
            if (to == now) return;
            was = now;
            now = to;
            at = Light.time() + place * 0.03;
        }
    }

    private List<One> all = List.of();

    // ---- which blocks are of one family

    /** Found out beside everything else, long before anybody asks: with many mods it takes a moment. */
    static void learn() {
        var level = Minecraft.getInstance().level;
        if (family != null || level == null) return;
        var recipes = level.getRecipeManager();
        var access = level.registryAccess();
        family = CompletableFuture.supplyAsync(() -> new Family(recipes, access), Util.backgroundExecutor()).exceptionally(e -> {
            Runo.LOG.warn("The families of blocks are not known", e);
            return new Family();
        });
    }

    /** The recipes or the tags are others now. */
    static void forget() {
        family = null;
    }

    /** The same, for whoever draws and cannot wait for it: null until it is there. */
    @Nullable
    static Family known() {
        learn();
        var f = family;
        return f == null ? null : f.getNow(null);
    }

    static Family family() {
        learn();
        var f = family;
        return f == null ? new Family() : f.join();
    }

    // ---- what there is

    /** Those that are drawn, how many of each, and which of them is the one that is changed. */
    void look(Map<Block, Integer> drawn, Block from) {
        var f = family();
        var l = new ArrayList<One>();
        drawn.forEach((b, n) -> {
            if (f.same(b, from)) l.add(new One(b, n));
        });
        l.sort(Comparator.comparing((One o) -> f.place(o.own) == null ? -1 : f.place(o.own).kind().ordinal()).thenComparing(o -> -o.many));
        for (var o : l) for (var old : all) if (old.now == o.own) { // it may still be turning into what it is
            o.was = old.was;
            o.at = old.at;
        }
        all = l;
    }

    void clear() {
        all = List.of();
    }

    boolean any() {
        return !all.isEmpty();
    }

    boolean along() {
        return along && any();
    }

    /** What the piece becomes, when it goes along. */
    @Nullable
    private static Block with(Block piece, @Nullable Family.Change c) {
        var to = c == null ? null : family().with(piece, c);
        return to != null && to != piece && Choice.follows(to.defaultBlockState(), piece.defaultBlockState()) ? to : null;
    }

    /** All that changes with one click: the block itself, and then its family. */
    Map<Block, BlockState> with(Block from, Block to) {
        var m = new LinkedHashMap<Block, BlockState>();
        m.put(from, to.defaultBlockState());
        if (!along()) return m;
        var c = family().change(from, to);
        for (var o : all) {
            var x = with(o.own, c);
            if (x != null) m.put(o.own, x.defaultBlockState());
        }
        return m;
    }

    /** They are asked for: until the drawing comes back, what is seen is what they will be. */
    void go(Map<Block, BlockState> with) {
        all = all.stream().map(o -> {
            var to = with.get(o.own);
            if (to == null) return o;
            var n = new One(to.getBlock(), o.many);
            n.was = o.was;
            n.at = o.at;
            return n;
        }).toList();
    }

    /** How many of them would go along with that one: what takes them all is offered before the others. */
    int goes(Block from, Block to) {
        var c = along() ? family().change(from, to) : null;
        return c == null ? 0 : (int) all.stream().filter(o -> family().reaches(o.own, c)).count();
    }

    // ---- the strip

    void draw(BookScreen on, GuiGraphics g, int x, Block from, @Nullable Block aim, boolean without, int mx, int my) {
        if (!any()) return;
        int y = on.getGuiTop() + TOP;
        boolean hot = over(on, mx, my);
        Choosing.panel(g, x - 1, y, x + Reading.WIDE - 2, y + TALL, hot ? 0xFFB5661A : 0x40704A2C, hot ? 0xF0FFF3C4 : along ? 0x50FFF3C4 : 0x18FFF3C4);
        boolean along = Kin.along && !without; // a block that is left out goes alone, whatever they do else
        tick(g, x + 2, y + 2, hot, along);
        Hud.fit(g, Minecraft.getInstance().font, tr(without ? "screen.leave.family" : "screen.family"), x + 11, y + 1, Reading.WIDE - 16, 0.75f, hot ? Reading.RUST : along ? Reading.INK : Reading.FAINT);
        var c = along && aim != null ? family().change(from, aim) : null;
        float step = Math.min(STEP, (Reading.WIDE - 6f) / all.size()), size = Math.min(0.7f, step / 17);
        for (int i = 0; i < all.size(); i++) {
            var o = all.get(i);
            var to = with(o.own, c);
            o.turn(to == null ? o.own : to, i);
            float left = x + 2 + i * step, k = Mth.clamp((float) (Light.time() - o.at) * 7, 0, 1), wide = Math.max(0.06f, Math.abs(1 - 2 * k));
            g.pose().pushPose();
            g.pose().translate(left + 8 * size, y + 9.5f, 0);
            g.pose().scale(size * wide, size, size);
            g.renderItem(new ItemStack(k < 0.5f ? o.was : o.now), -8, 0);
            g.pose().popPose();
            if (!along && !without || aim != null && to == null) { // it stays as it is
                g.pose().pushPose();
                g.pose().translate(0, 0, 150);
                g.fill((int) left - 1, y + 9, Mth.ceil(left + 16 * size) + 1, y + TALL - 1, along ? 0xB0EBDDB8 : 0x90EBDDB8);
                g.pose().popPose();
            }
            if (step > 11) Choosing.tiny(g, Hud.number(o.many), (int) (left + 16 * size) + 1, y + 16);
            if (mx >= left - 1 && mx < left + step - 1 && my >= y + 9 && my < y + TALL) on.tip(List.of(o.own.getName(), Component.literal("× " + Words.number(o.many)).withStyle(ChatFormatting.GRAY), says(from)));
        }
        if (hot && my < y + 9) on.tip(List.of(says(from)));
    }

    /** What a click there does. */
    private static Component says(Block from) {
        return (along ? tr("screen.family.off", from.getName()) : tr("screen.family.on")).copy().withStyle(ChatFormatting.GRAY);
    }

    private static void tick(GuiGraphics g, int x, int y, boolean hot, boolean along) {
        Choosing.panel(g, x, y, x + 7, y + 7, hot ? Reading.RUST : 0xFF9A7A52, hot ? 0xFFFFF8DC : 0x80FFF8DC);
        if (!along) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 1);
        for (int i = 0; i < 6; i++) g.fill(x + 1 + i, y + (i < 2 ? 3 + i : 6 - i), x + 2 + i, y + (i < 2 ? 5 + i : 8 - i), Reading.RUST); // a stroke of the pen, that does not mind the edge
        g.pose().popPose();
    }

    /** What goes along with that one, and what does not, in words. {@code enough} tells whether there are so many of it. */
    List<Component> told(Block from, Block to, Predicate<Map.Entry<Block, Integer>> enough) {
        var l = new ArrayList<Component>();
        if (!along()) return l;
        var c = family().change(from, to);
        for (var o : all) {
            var x = with(o.own, c);
            if (x != null) l.add(Component.literal("+ " + Words.number(o.many) + " ").append(x.getName()).withStyle(enough.test(Map.entry(x, o.many)) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        var stay = all.stream().filter(o -> with(o.own, c) == null).toList(); // the strip shows which they are, and a line for each would cover all that is on offer
        if (stay.size() > 2) l.add(tr("screen.family.stay", stay.size()).copy().withStyle(ChatFormatting.DARK_GRAY));
        else for (var o : stay) l.add(tr("screen.family.stays", o.own.getName()).copy().withStyle(ChatFormatting.DARK_GRAY));
        return l;
    }

    // ---- the mouse

    private boolean over(BookScreen on, double mx, double my) {
        int x = on.getGuiLeft() + Reading.LEFT, y = on.getGuiTop() + TOP;
        return any() && mx >= x && mx < x + Reading.WIDE && my >= y && my < y + TALL;
    }

    boolean click(BookScreen on, double mx, double my) {
        if (!over(on, mx, my)) return false;
        along = !along;
        return true;
    }

    private static Component tr(String key, Object... with) {
        return Component.translatable("runo." + key, with);
    }
}
