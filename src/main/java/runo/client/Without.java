package runo.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;
import runo.core.BlockMap;
import runo.core.Leave;
import runo.core.View;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * On the leaf where a block is changed for another, the way to have none of it: before everything that is on offer, and unlike any of it. What stood on
 * it goes along, and that is told before the click. On the leaf beside is what was left out so far, to be let in again.
 */
final class Without {
    /** How much lower that makes all that is on offer. */
    static final int HIGH = 20;
    private static final int TALL = 18, NAMED = 3, HEAD = 11, ROW = 13, SMALL = 14;
    private static final int PAPER = 0xE9D8AE;

    /** What would go along with the block that is looked at, and of which drawing that is known. */
    private Map<Block, Integer> along = Map.of();
    private Block knownOf = Blocks.AIR;
    @Nullable private BlockMap knownIn;
    private long knownAt = -1;
    private double lookedAt = -10, changedAt = -10;
    /** When it was asked for. */
    private double went = -10;
    /** The last that was asked to be out of a drawing: it may have been all there was in it. */
    @Nullable private static Block last;
    private static double lastAt = -10;

    // ---- what goes along

    /** It is gone over again only once the drawing rests for a moment, or when somebody is about to click: a work that is going on changes with every tick. */
    private void look(Block of, @Nullable ClientBook.Drawn drawn, runo.core.Layers under, boolean hot) {
        if (drawn == null || of == Blocks.AIR) {
            along = Map.of();
            knownIn = null;
            return;
        }
        double now = Light.time();
        if (knownOf != of || knownIn != drawn.map) {
            along = Map.of();
            knownOf = of;
            knownIn = drawn.map;
            knownAt = -1;
            lookedAt = -10;
            changedAt = now;
        }
        if (knownAt == drawn.version || now - lookedAt < 0.3 || !hot && now - changedAt < 0.15) return;
        knownAt = drawn.version;
        lookedAt = now;
        along = Leave.along(of, drawn.map, drawn.sources::contains, new View(Minecraft.getInstance().level, drawn.map, under));
    }

    // ---- the one that is on offer

    void draw(BookScreen on, GuiGraphics g, int x, int y, Block of, int many, @Nullable ClientBook.Drawn drawn, runo.core.Layers under, boolean family, boolean hot) {
        look(of, drawn, under, hot);
        var font = Minecraft.getInstance().font;
        boolean live = many > 0;
        hot &= live;
        Choosing.panel(g, x - 1, y - 1, x + Reading.WIDE - 2, y + TALL - 1, hot ? Reading.RUST : 0x70704A2C, hot ? 0xFFF9EBC4 : 0x40FFF3C4);
        gone(g, of, x, y, 1, hot, went);
        if (live) Choosing.tiny(g, Hud.number(many), x + 17, y + 12);
        int room = Reading.WIDE - 25, more = along.values().stream().mapToInt(n -> n).sum();
        Hud.fit(g, font, tr("screen.leave"), x + 21, y, room, 0.9f, hot ? Reading.RUST : live ? Reading.INK : Reading.FAINT);
        Hud.fit(g, font, live && more > 0 ? tr("screen.leave.more", Words.number(more)) : tr("screen.leave.same"), x + 21, y + 8, room, 0.65f, live && more > 0 ? Reading.RUST : Reading.FAINT);
        if (!hot) return;
        var tip = new ArrayList<Component>();
        tip.add(tr("screen.leave").copy().append(": " + Words.number(many) + " × ").append(of.getName()));
        tip.add(tr("screen.leave.why").copy().withStyle(ChatFormatting.GRAY));
        if (more > 0) {
            tip.add(tr("screen.leave.along").copy().withStyle(ChatFormatting.GOLD));
            int n = 0;
            for (var e : along.entrySet()) {
                if (++n > 4) {
                    tip.add(Component.literal("…").withStyle(ChatFormatting.GOLD));
                    break;
                }
                tip.add(Component.literal("  " + Words.number(e.getValue()) + " × ").append(e.getKey().getName()).withStyle(ChatFormatting.GOLD));
            }
        }
        if (family) tip.add(tr("screen.leave.family").copy().withStyle(ChatFormatting.DARK_GRAY));
        on.tip(tip);
    }

    /** The block as what is not to be: faint, in a frame that is only sewn, and grain by grain it goes away as light. {@code size} is 1 for a whole place. */
    private static void gone(GuiGraphics g, Block of, int x, int y, float size, boolean hot, double went) {
        int wide = Math.round(16 * size);
        float now = Mth.clamp(1 - (float) (Light.time() - went) / 0.8f, 0, 1);
        if (of != Blocks.AIR) {
            g.pose().pushPose();
            g.pose().translate(x + wide / 2f, y + wide / 2f, 0);
            float k = size * (0.8f - 0.3f * now);
            g.pose().scale(k, k, k);
            g.renderItem(new ItemStack(of), -8, -8);
            g.pose().popPose();
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 170);
        g.fill(x, y, x + wide, y + wide, (hot ? 0x70 : 0x9C) << 24 | PAPER);
        // The frame: stitches, that go round under the pointer.
        int round = 4 * (wide - 1), run = hot ? (int) (Light.time() * 9) : 0, ink = hot ? Reading.RUST : 0xFF9A7A52;
        for (int i = 0; i < round; i++) {
            if ((i + run) % 5 > 2) continue;
            int side = i / (wide - 1), at = i % (wide - 1);
            int px = side == 0 ? x + at : side == 1 ? x + wide - 1 : side == 2 ? x + wide - 1 - at : x, py = side == 0 ? y : side == 1 ? y + at : side == 2 ? y + wide - 1 : y + wide - 1 - at;
            g.fill(px, py, px + 1, py + 1, ink);
        }
        if (size == 1) {
            int grains = now > 0 ? 14 : 6;
            for (int i = 0; i < grains; i++) {
                float t = (float) ((Light.time() * (now > 0 ? 1.6 : 0.45) + i * 0.618) % 1), a = Mth.sin(t * Mth.PI) * (hot || now > 0 ? 1 : 0.6f);
                Pen.mark(g, x + 3 + i * 7 % 11 + 1.5f * Mth.sin(t * 5 + i), y + 11 - 15 * t, 1.7f - t, 0, Light.DOT, Light.fade(i % 2 == 0 ? Pen.AMBER : Pen.EMBER, a));
            }
            if (now > 0) Pen.mark(g, x + 8, y + 8, 6 + 14 * (1 - now), 0, Light.RING, Light.fade(Pen.EMBER, 0.8f * now));
            Pen.flush(g);
        }
        g.pose().popPose();
    }

    /** One click is enough: with the next, another block that has come in its place would go as well. */
    boolean done() {
        return Light.time() - went < 0.6;
    }

    /** It is asked for: no longer is any of that block in the drawing, once the server says so. */
    void go(@Nullable UUID work, Block of, @Nullable ClientBook.Drawn drawn) {
        went = lastAt = Light.time();
        last = work == null ? of : null;
        if (drawn != null) Fading.ask(drawn, of);
        Net.toServer(new ToServer.Leave(work, of, false));
    }

    /** Why there is no drawing any more, for a moment after it went with the only block it had. */
    @Nullable
    static Component why() {
        return last != null && Light.time() - lastAt < 12 ? tr("say.left_out_all", last.getName(), Keys.UNDO.getTranslatedKeyMessage()) : null;
    }

    // ---- what is out

    /** When each of them was first seen there, to show which one is new. */
    private static final Map<Block, Double> SINCE = new HashMap<>();

    /** How much of the leaf they take: by name while there is room for that, and else one beside the other. */
    static int tall(List<ToClient.Out> out) {
        return out.isEmpty() ? 0 : HEAD + (named(out) ? out.size() * ROW : 18);
    }

    private static boolean named(List<ToClient.Out> out) {
        return out.size() <= (Shelf.there() ? 1 : NAMED);
    }

    static void out(BookScreen on, GuiGraphics g, List<ToClient.Out> out, int x, int y, int mx, int my) {
        SINCE.keySet().removeIf(b -> out.stream().noneMatch(o -> o.of() == b));
        if (out.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        g.fill(x, y - 2, x + Reading.WIDE, y - 1, 0x508E2A22);
        Hud.fit(g, font, tr("screen.out"), x, y, Reading.WIDE, 0.75f, Reading.FAINT);
        int at = at(out, x, y, mx, my);
        for (int i = 0; i < out.size(); i++) {
            var o = out.get(i);
            boolean hot = i == at;
            float fresh = Mth.clamp(1 - (float) (Light.time() - SINCE.computeIfAbsent(o.of(), b -> Light.time())) / 0.8f, 0, 1);
            var many = Component.literal(Hud.number(o.many()) + (o.along() > 0 ? " + " + Hud.number(o.along()) : ""));
            if (named(out)) {
                int ry = y + HEAD + i * ROW - 1;
                if (hot || fresh > 0) g.fill(x - 2, ry - 1, x + Reading.WIDE + 2, ry + ROW - 1, hot ? 0x405C8A3A : (int) (0x60 * fresh) << 24 | 0xFFC94A);
                gone(g, o.of(), x, ry, 0.7f, hot, -10);
                var name = hot ? o.of().getName().withStyle(ChatFormatting.UNDERLINE) : o.of().getName();
                int side = Mth.ceil(font.width(many) * 0.75f);
                Hud.fit(g, font, name, x + 15, ry + 2, Reading.WIDE - 19 - side, 0.75f, hot ? Reading.LEAF : Reading.INK);
                Hud.fit(g, font, many, x + Reading.WIDE - side, ry + 2, side + 1, 0.75f, Reading.FAINT);
            } else {
                int rx = x + i % (Reading.WIDE / SMALL) * SMALL, ry = y + HEAD;
                if (i >= Reading.WIDE / SMALL) break;
                gone(g, o.of(), rx, ry, 0.75f, hot, -10);
                Choosing.tiny(g, Hud.number(o.many()), rx + 13, ry + 9);
            }
            if (!hot) continue;
            var tip = new ArrayList<Component>(List.of(o.of().getName(), Component.literal("× " + Words.number(o.many())).withStyle(ChatFormatting.GRAY)));
            if (o.along() > 0) tip.add(tr("screen.out.along", Words.number(o.along())).copy().withStyle(ChatFormatting.GRAY));
            tip.add(tr("screen.out.back").copy().withStyle(ChatFormatting.GREEN));
            on.tip(tip);
        }
    }

    /** Which of them is under the pointer, or -1. */
    private static int at(List<ToClient.Out> out, int x, int y, double mx, double my) {
        for (int i = 0; i < out.size(); i++) {
            if (named(out)) {
                int ry = y + HEAD + i * ROW - 2;
                if (mx >= x - 2 && mx < x + Reading.WIDE + 2 && my >= ry && my < ry + ROW) return i;
            } else if (i < Reading.WIDE / SMALL && mx >= x + i * SMALL && mx < x + (i + 1) * SMALL && my >= y + HEAD - 1 && my < y + HEAD + SMALL) return i;
        }
        return -1;
    }

    /** One of them is let in again. */
    static boolean click(List<ToClient.Out> out, int x, int y, double mx, double my) {
        int i = at(out, x, y, mx, my);
        if (i < 0) return false;
        var of = out.get(i).of();
        Net.toServer(new ToServer.Leave(Agenda.without(of), of, true));
        return true;
    }

    private static Component tr(String key, Object... with) {
        return Component.translatable("runo." + key, with);
    }
}
