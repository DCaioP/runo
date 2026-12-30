package runo.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.Runo;
import runo.book.BookData;
import runo.book.Page;
import runo.core.Job;
import runo.core.Rack;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The page bar in the place of the hotbar, what is in use over it, the bill beside it, and what the book has to say. */
final class Hud {
    static final ResourceLocation TEX = Runo.id("textures/gui/hud.png");
    private static final int STEP = 21, ROW = 21, STRIP = 16, LIFT = STRIP + 2, TOOL = 16, TAKEN = 20, PANEL = 0xC0201512, EDGE = 0xFF7D3A22;
    static final List<net.minecraftforge.registries.RegistryObject<net.minecraft.world.item.Item>> COVERS = List.of(ModRegistry.GRIMOIRE, ModRegistry.GRIMOIRE_DIAMOND, ModRegistry.GRIMOIRE_NETHERITE);
    /** One page of the bar that is not in use. */
    private static final int SMALL = 10;
    private static int namedPage = -1, namedSize = -1, barred;
    private static double namedAt, barredAt;
    @Nullable private static Page hinted;
    private static double hintedAt;
    private static boolean drawn, bared, turned, wielded;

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
            active(g, mc, shown, partial, w, h);
            bar(g, mc, shown, w, h);
            other(g, mc.font, shown, w, h);
            way(g, mc.font, shown, w, h);
            // About what is aimed at, so only while something is: some packs draw all this over the screen that is open.
            if (shown > 0.6f && (mc.screen == null || mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) {
                if (ClientBook.book.pages().stream().allMatch(ItemStack::isEmpty)) center(g, mc.font, Component.translatable("runo.hud.no_pages", key(Keys.PAGES)), w / 2, h - 58 - LIFT, 0xFFF0C0, 1);
                pointer(g, mc, w, h);
                Spyglass.pointer(g, mc, w, h);
                bill(g, mc.font, w, h);
                Modes.draw(g, mc.font, partial, w, h);
                if (Config.HINTS.get()) hints(g, mc.font, w, h);
            }
        }
        said(g, mc.font, w, h);
        RenderSystem.disableBlend();
    }

    // ---- the bar

    private static void bar(GuiGraphics g, Minecraft mc, float shown, int w, int h) {
        int from = ClientBook.bar() * BookData.BAR;
        if (barred != from) {
            barred = from;
            barredAt = ClientBook.seconds;
        }
        float risen = Mth.clamp((float) (ClientBook.seconds - barredAt) / 0.22f, 0, 1);
        int x0 = w / 2 - (STEP * 9 + 12) / 2, y = h - 22 + (int) ((1 - shown) * 26);
        g.blit(TEX, x0, y, 50, 0, 6, 22, 128, 64);
        g.blit(TEX, x0 + 6 + STEP * 9, y, 58, 0, 6, 22, 128, 64);
        for (int i = 0; i < BookData.BAR; i++) {
            // The pages open one after the other, from the middle.
            float k = Mth.clamp(shown * 2.2f - Math.abs(i - 4) * 0.28f, 0, 1) * Mth.clamp(risen * 2.2f - Math.abs(i - 4) * 0.28f, 0, 1);
            if (k <= 0) continue;
            boolean on = from + i == ClientBook.book.page() && !ClientBook.book.bare() && !ClientBook.wields();
            int x = x0 + 6 + i * STEP, py = y - (on ? 3 : 0) + (int) ((1 - k) * 12);
            if (ClientBook.wields()) g.setColor(0.6f, 0.58f, 0.56f, 1); // the wheel and the numbers are of the tools now
            g.blit(TEX, x, py, on ? 24 : 0, 0, 22, 22, 128, 64);
            var s = ClientBook.stackOf(from + i);
            if (!s.isEmpty()) g.renderItem(s, x + 3, py + 3);
            g.setColor(1, 1, 1, 1);
            if (s.isEmpty() && !ClientBook.wields()) g.drawString(mc.font, String.valueOf(i + 1), x + 11 - mc.font.width(String.valueOf(i + 1)) / 2, py + 7, 0x9A7A5232, false);
        }
    }

    /** Before the bar, small: the pages of the other one, and the key that brings them. */
    private static void other(GuiGraphics g, Font f, float shown, int w, int h) {
        if (!ClientBook.otherBar()) return;
        int from = (1 - ClientBook.bar()) * BookData.BAR, x = w / 2 - (STEP * 9 + 12) / 2 - 5 - 9 * SMALL, y = h - 1 - SMALL + (int) ((1 - shown) * 26);
        g.fill(x - 1, y - 1, x + 9 * SMALL, y + SMALL, 0x90140C0A);
        for (int i = 0; i < BookData.BAR; i++) {
            g.fill(x + i * SMALL, y, x + i * SMALL + SMALL - 1, y + SMALL - 1, 0x60E6D8B4);
            var s = ClientBook.stackOf(from + i);
            if (s.isEmpty()) continue;
            g.pose().pushPose();
            g.pose().translate(x + i * SMALL + 0.5f, y + 0.5f, 0);
            g.pose().scale(0.5f, 0.5f, 1);
            g.renderItem(s, 0, 0);
            g.pose().popPose();
        }
        var k = Keys.BAR.isUnbound() ? Words.key(Minecraft.getInstance().options.keySprint).copy().append(" + ").append(Component.translatable("runo.button.wheel")).getString() : key(Keys.BAR);
        var says = Component.literal(capital(k)).append(": ").append(Component.translatable("runo.guide.keys.bar"));
        int end = x + 9 * SMALL - 1;
        if (Config.HINTS.get() && end - f.width(says) > 4) {
            g.fill(end - f.width(says) - 3, y - 14, end + 1, y - 2, 0x70140C0A);
            g.drawString(f, says, end - f.width(says), y - 12, 0xE6D8B4, true);
        } else g.drawString(f, capital(k), x, y - 11, 0xFFE6A0, true);
    }

    /** At the end of the bar, always: how to get into the book. With a rune on every page the mouse belongs to the tools, and nobody would guess. */
    private static void way(GuiGraphics g, Font f, float shown, int w, int h) {
        if (Keys.PAGES.isUnbound()) return;
        int x = w / 2 + (STEP * 9 + 12) / 2 + 5, y = h - 22 + (int) ((1 - shown) * 26);
        g.blit(TEX, x, y, 0, 0, 22, 22, 128, 64);
        g.renderItem(new ItemStack(COVERS.get(Mth.clamp(ClientBook.book.cover(), 0, 2)).get()), x + 3, y + 3);
        boolean wheel = Keys.PAGES.matchesMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        if (wheel) {
            g.pose().translate(x + 20, y + 14, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            Lesson.mouse(g, 0, 0, Lesson.WHEEL, false, 1);
        } else g.drawString(f, key(Keys.PAGES), x + 21 - f.width(key(Keys.PAGES)), y + 13, 0xFFE6A0, true);
        g.pose().popPose();
        int room = Math.min(84, w - x - 36);
        if (!Config.HINTS.get() || room <= 40) return;
        var rows = new ArrayList<>(f.split(Component.translatable("runo.hud.open", capital(key(Keys.PAGES))), room));
        if (!Minecraft.getInstance().options.keyPickItem.isUnbound()) rows.addAll(f.split(Component.translatable("runo.hud.pick", capital(key(Minecraft.getInstance().options.keyPickItem))), room));
        int wide = rows.stream().mapToInt(f::width).max().orElse(0), top = Math.min(y + 11 - rows.size() * 5, h - 1 - rows.size() * 10);
        g.fill(x + 28, top - 2, x + 34 + wide, top + rows.size() * 10, 0x70140C0A);
        for (int i = 0; i < rows.size(); i++) g.drawString(f, rows.get(i), x + 31, top + i * 10, 0xE6D8B4, true);
    }

    /** How far what the game shows over the bar goes up, to leave room for what is in use. */
    static int lift(float partial) {
        var p = Minecraft.getInstance().player;
        if (p == null || p.isSpectator() || ClientBook.book == null) return 0;
        float k = Mth.clamp(Mth.lerp(partial, ClientBook.shownBefore, ClientBook.shown), 0, 1);
        return Math.round(LIFT * k * k * (3 - 2 * k));
    }

    /** Over the bar, always: the rune in the hand and how it is set, the tools that do the breaking, the gifts, and what hurries the work. */
    private static void active(GuiGraphics g, Minecraft mc, float shown, float partial, int w, int h) {
        var b = ClientBook.book;
        var f = mc.font;
        var p = ClientBook.page();
        boolean whole = Gesture.whole(p);
        int size = p == null || p.max == 0 ? -1 : whole ? 1000 : Gesture.size(p), wide = STEP * 9 + 12, x = w / 2 - wide / 2, y = h - 25 - STRIP + (int) ((1 - shown) * 44);
        if (namedPage != b.page() || namedSize != size) {
            namedPage = b.page();
            namedSize = size;
            namedAt = ClientBook.seconds;
        }
        float fresh = (float) Mth.clamp(1 - (ClientBook.seconds - namedAt) * 1.6, 0, 1);
        g.fill(x, y, x + wide, y + STRIP, PANEL);
        int edge = 0xFF000000 | Light.mix(EDGE & 0xFFFFFF, 0xFFC94A, fresh);
        g.fill(x, y, x + wide, y + 1, edge);
        g.fill(x, y + STRIP - 1, x + wide, y + STRIP, edge);

        // From the right: the hourglasses, all of them together, and before them the tools there are.
        int at = x + wide - 3, glasses = new Rack(b.tools(), -1).glasses();
        if (glasses > 0) {
            var n = "×" + glasses;
            at -= f.width(n) + 12;
            g.pose().pushPose();
            g.pose().translate(at + 6, y + 8, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180 * Floating.turned(0, Light.time(), ClientBook.working())));
            small(g, Floating.GLASS, -6, -6, 0.75f);
            g.pose().popPose();
            g.drawString(f, n, at + 12, y + 4, 0xFFE6A0, false);
            at -= 3;
        }
        int[] tools = Floating.places(b.tools(), Rack::isTool), gifts = Floating.places(b.tools(), Rack::isGift);
        boolean wields = ClientBook.wields(), many = tools.length + gifts.length + (wields ? 1 : 0) > 3; // a little closer together, or the rune would have no room for its name
        int step = many ? TOOL - 3 : TOOL;
        for (int k = gifts.length - 1; k >= 0; k--) {
            at -= step;
            var s = b.tools().get(gifts[k]);
            boolean plume = s.is(Plumes.ITEM.getItem()), aloft = plume && Plumes.aloft(); // lit while it holds somebody up, dark while it could not
            g.fill(at, y + 1, at + step - 1, y + STRIP - 1, Light.fade(0xFFC94A, aloft ? 0.3f + 0.25f * Light.pulse(2.4, 0) : 0.12f + 0.1f * Light.pulse(2.4, gifts[k])));
            if (plume && !Plumes.ready()) g.setColor(0.35f, 0.33f, 0.32f, 1);
            int up = aloft && !runo.Config.STEADY_LIGHT.get() ? (int) Math.round(Light.pulse(2.4, 1)) : 0;
            small(g, s, many ? at : at + 1, (many ? y + 2 : y + 1) - up, many ? 0.75f : 0.875f);
            g.setColor(1, 1, 1, 1);
        }
        if (tools.length == 0) {
            var c = Component.translatable(ClientBook.free() ? "runo.hud.creative" : "runo.hud.no_tools");
            int room = Math.min(84, f.width(c));
            fit(g, f, c, at -= room, y + 4, room, 1, ClientBook.free() ? 0xCDB688 : 0xFF9A80);
        } else {
            at -= tools.length * step + (wields ? TAKEN : 0);
            for (int k = wields ? -1 : 0, tx = at; k < tools.length; k++) { // whichever is best goes before them, and the one that is taken up has more room
                int i = k < 0 ? Rack.ANY : tools[k];
                if (wields && i == b.wield()) {
                    taken(g, b.tools(), tools, k, tx, y);
                    tx += TAKEN;
                    continue;
                }
                if (k < 0) {
                    g.fill(tx, y + 1, tx + step - 1, y + STRIP - 1, 0x30E6D8B4);
                    fan(g, b.tools(), tools, tx + (step - 1) / 2f, y + STRIP / 2f, 0.8f);
                    tx += step;
                    continue;
                }
                var s = b.tools().get(i);
                boolean off = !wields && b.lock() >= 0 && b.lock() != i, worn = Rack.isWorn(s);
                float busy = ClientBook.working() ? Flight.reach(mc.player.getId(), i, true, partial) : 0;
                g.fill(tx, y + 1, tx + step - 1, y + STRIP - 1, worn ? 0x80A02018 : busy > 0 ? Light.fade(0xFFC94A, 0.1f + 0.5f * busy) : wields && i == ClientBook.inHand() ? 0x80FFC94A : 0x30E6D8B4);
                if (off) g.setColor(0.35f, 0.33f, 0.32f, 1);
                if (many) small(g, s, tx, y + 2, 0.75f);
                else small(g, s, tx + 1, y + 1, 0.875f);
                g.setColor(1, 1, 1, 1);
                if (b.lock() == i) g.fill(tx, y + STRIP - 2, tx + step - 1, y + STRIP - 1, 0xFFFFC94A);
                tx += step;
            }
            if (!Keys.TOOLS.isUnbound()) { // up to them, and down again
                var up = key(Keys.TOOLS);
                g.drawString(f, up, at -= f.width(up) + 4, y + 4, 0xFFE6A0, false);
            }
        }
        at -= 5;

        var rune = ClientBook.stackOf(b.page());
        if (wields) {
            var s = ClientBook.inHand() < 0 ? ItemStack.EMPTY : b.tools().get(ClientBook.inHand());
            small(g, s, x + 3, y + 2, 0.75f);
            fit(g, f, b.wield() == Rack.ANY ? Component.translatable("runo.hud.wield.any") : s.getHoverName(), x + 18, y, at - x - 18, 0.8f, 0xFFE6A0);
            fit(g, f, Component.translatable("runo.hud.wield"), x + 18, y + 7, at - x - 18, 0.7f, 0xCDB688);
            return;
        }
        if (p == null) {
            var held = mc.player.getMainHandItem();
            if (held.isEmpty() || held.getItem() instanceof runo.book.BookItem) {
                fit(g, f, Component.translatable(b.bare() ? "runo.hud.by_hand" : "runo.hud.empty_page"), x + 5, y + 4, at - x - 5, 1, 0x9A8A6A);
                return;
            }
            small(g, held.copyWithCount(1), x + 3, y + 2, 0.75f);
            fit(g, f, held.getHoverName(), x + 18, y, at - x - 18, 0.8f, 0xFFE6A0);
            fit(g, f, Component.literal("×" + number(mc.player.getInventory().countItem(held.getItem())) + " · ").append(Component.translatable("runo.hud.by_hand")), x + 18, y + 7, at - x - 18, 0.7f, 0xCDB688);
            return;
        }
        small(g, rune, x + 3, y + 2, 0.75f);
        Component how = null;
        if (p == Page.SLOPE || p == Page.RIVER) how = Component.translatable("runo.width", size * 2 + 1);
        else if (whole) how = Component.translatable("runo.mode.whole");
        else if (p == Page.COMPASS) {
            how = Component.translatable("runo.mode.compass." + Gesture.shape).append(" · ").append(size == 0 ? Component.translatable("runo.hud.full") : Component.translatable(Gesture.shape().strung() ? "runo.hud.wide" : "runo.hud.thick", size));
            if (runo.core.Shape.natural(Gesture.shape(), 1) == 0 && Gesture.shape() != runo.core.Shape.Kind.LINE && !Lines.sheet()) how = how.copy().append(" · ").append(Component.translatable("runo.hud.height", Gesture.tall()));
        } else if (size >= 0 && (p != Page.PLATE || Gesture.grove > 0)) how = Component.translatable("runo.size", size * 2 + 1);
        if (p == Page.PLATE && Gesture.grove > 0) how = Component.translatable("runo.mode.grove." + (Gesture.grove - 1)).append(" · ").append(how);
        if (p == Page.SLOPE && Gesture.ramp > 0) how = Component.translatable("runo.mode.slope.1").append(" · ").append(how);
        if (p == Page.PEBBLE) how = Component.translatable("runo.mode.pebble." + Gesture.sculpt).append(" · ").append(how);
        if (p == Page.WIND) how = how.copy().append(" · ").append(Component.translatable("runo.mode.wind", Gesture.wind, runo.core.HeightMath.STRONGEST));
        if (p == Page.MOUNTAIN) how = Component.translatable("runo.mode.mountain." + Gesture.heap).append(" · ").append(how);
        if (p == Page.PLAIN && Gesture.plain > 0) how = Modes.of(p).get(Gesture.plain).name().copy().append(" · ").append(how);
        if (Gesture.hollow(p)) how = how.copy().append(" · ").append(Component.translatable("runo.hud.hollow"));
        if (p == Page.MOSS && Gesture.moss > 0) how = Component.translatable("runo.mode.moss." + Gesture.moss).append(" · ").append(how);
        if (p == Page.PLUMB && Gesture.fold > 0) how = Component.translatable("runo.mode.plumb." + Gesture.fold);
        else if (Gesture.mirror(mc.player.blockPosition()) != null && (p.op != null || p == Page.PLATE)) { // as a picture: a word would not always have room
            at -= 15;
            Modes.picture(g, ClientBook.flip().x() && ClientBook.flip().z() ? "quarters" : "mirror", at, y, 14);
        }
        int tx = x + 18, room = at - tx;
        if (how == null) fit(g, f, rune.getHoverName(), tx, y + 4, room, 0.9f, 0xFFE6A0);
        else {
            fit(g, f, rune.getHoverName(), tx, y, room, 0.8f, 0xFFE6A0);
            fit(g, f, how, tx, y + 7, room, 0.7f, 0xCDB688);
        }
    }

    /** All the tools in the room of one, or the first three: whichever of them is best. */
    private static void fan(GuiGraphics g, List<ItemStack> all, int[] tools, float x, float y, float k) {
        int n = Math.min(3, tools.length);
        for (int i = 0; i < n; i++) {
            g.pose().pushPose();
            g.pose().translate(x + (i - (n - 1) / 2f) * 4 * k, y + (n == 3 && i == 1 ? -2.5f : 1.5f) * k, i);
            g.pose().scale(0.6f * k, 0.6f * k, 1);
            g.renderItem(all.get(tools[i]), -8, -8);
            g.pose().popPose();
        }
    }

    /** The one that is taken up, larger than the others, in a frame like the one of the page in use; {@code k} -1 for whichever is best. */
    private static void taken(GuiGraphics g, List<ItemStack> all, int[] tools, int k, int x, int y) {
        g.fill(x, y - 1, x + TAKEN - 1, y + STRIP + 2, 0xFFFFC94A);
        g.fill(x + 1, y, x + TAKEN - 2, y + STRIP + 1, 0xFF4A3020);
        if (k < 0) fan(g, all, tools, x + TAKEN / 2f - 0.5f, y + STRIP / 2f + 0.5f, 1.15f);
        else small(g, all.get(tools[k]), x + 1, y, 1);
    }

    /** An item smaller than a place for one, with how worn it is. */
    static void small(GuiGraphics g, ItemStack s, int x, int y, float k) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        g.renderItem(s, 0, 0);
        g.renderItemDecorations(Minecraft.getInstance().font, s, 0, 0);
        g.pose().popPose();
    }

    // ---- next to the crosshair: what is being measured

    private static void pointer(GuiGraphics g, Minecraft mc, int w, int h) {
        var p = ClientBook.page();
        if (p == null || Modes.isOpen()) return; // the fan is in the same place, and says the same
        Component c = null;
        var aim = Gesture.aim;
        if (p == Page.STAKE) {
            var b = Gesture.box != null ? Gesture.box : ClientBook.selection();
            if (b == null && (aim == null || !runo.core.Whole.is(Gesture.seen(aim.getBlockPos())))) return;
            c = b == null ? Component.translatable("runo.hud.all").withStyle(ChatFormatting.GRAY) : Component.translatable("runo.hud.area", b.getXSpan(), b.getZSpan(), b.getYSpan());
            int by = Gesture.stretched();
            if (by != 0) c = c.copy().append(Component.literal("  " + (by > 0 ? "+" : "") + by).withStyle(ChatFormatting.LIGHT_PURPLE));
        } else if (p == Page.TIDE) c = Gesture.tide == null ? null : tide(Gesture.tide);
        else if (p.pulls() && Gesture.dragging()) c = Component.translatable("runo.hud.pull", (p == Page.WELL ? "-" : "+") + Gesture.amount()).append(spared());
        else if (p == Page.PLUMB && Gesture.fold > 0) {
            var f = Gesture.folded();
            c = Component.translatable(Gesture.unfolds(f) ? "runo.hud.mirror.off" : f != null ? "runo.hud.mirror.set" : "runo.mode.plumb." + Gesture.fold);
        } else if (p == Page.PLUMB && aim != null) {
            int d = aim.getBlockPos().getY() - Gesture.zero;
            c = Component.translatable("runo.hud.height", (d > 0 ? "+" : "") + d).append(Component.literal("  "));
            if (Gesture.mark != null && !Gesture.mark.equals(aim.getBlockPos())) {
                double far = Math.hypot(aim.getBlockPos().getX() - Gesture.mark.getX(), aim.getBlockPos().getZ() - Gesture.mark.getZ());
                c = c.copy().append(Component.translatable("runo.hud.far", Math.round(far)).withStyle(ChatFormatting.GOLD)).append("  ");
                if (far > 0 && d != 0) c = c.copy().append(Component.literal(Math.round(Math.toDegrees(Math.atan2(Math.abs(d), far))) + "°  "));
            }
            c = c.copy().append(Component.literal("y " + aim.getBlockPos().getY()).withStyle(ChatFormatting.GRAY));
        } else if (Lines.strung(p) && (Lines.inHand() || Lines.lit != null)) c = strung(p);
        else if ((p == Page.SLOPE || p == Page.RIVER) && Gesture.dragging() && Gesture.start() != null && aim != null) {
            var d = aim.getBlockPos().subtract(Gesture.start());
            c = Component.literal((int) Math.round(p == Page.RIVER && Gesture.op != null && !Gesture.BENDS.isEmpty() ? runo.core.Curve.length(Gesture.op.course()) : Math.hypot(d.getX(), d.getZ())) + (d.getY() == 0 ? "" : "  " + (d.getY() > 0 ? "+" : "") + d.getY()));
            if (p == Page.RIVER) c = c.copy().append(Component.literal("  ")).append(Component.translatable("runo.hud.depth", Gesture.amount()));
        } else if (p == Page.COMPASS && Gesture.dragging() && Gesture.end() != null) c = measured();
        else if (p == Page.COMPASS) {
            c = Component.translatable("runo.mode.compass." + Gesture.shape);
            if (Lines.mix() > 0) c = c.copy().append("  ").append(Component.translatable("runo.mode.moss.4").withStyle(ChatFormatting.GREEN));
        }
        else if (p == Page.TRAIL) c = Component.translatable("runo.mode.trail." + Gesture.way).append(Lines.mix() == 0 ? Component.empty() : Component.literal("  ").append(Component.translatable("runo.mode.moss.4")).withStyle(ChatFormatting.GREEN)).append(Component.literal("  ").append(ClientBook.mold() == null ? Component.translatable("runo.screen.molds.without") : Molds.called(ClientBook.mold())).withStyle(ClientBook.mold() == null ? ChatFormatting.GRAY : ChatFormatting.GOLD));
        else if (p == Page.SLOPE && Gesture.ramp > 0) c = Component.translatable("runo.mode.slope.1");
        else if (p == Page.SEED) c = Component.translatable("runo.mode.seed." + Gesture.sown);
        else if (p == Page.RAIN) c = Component.translatable("runo.mode.rain." + Gesture.rain);
        else if (p == Page.RIVER) c = Component.translatable(Gesture.dry ? "runo.mode.river.dry" : "runo.mode.river.water");
        else if (p == Page.PEBBLE) c = Component.translatable("runo.mode.pebble." + Gesture.sculpt);
        else if (p == Page.MOUNTAIN) {
            c = Component.translatable("runo.mode.mountain." + Gesture.heap);
            if (aim != null && Gesture.again(p) > 0) c = c.copy().append(Component.literal("  ")).append(again(p));
        } else if ((p == Page.SPROUT || p == Page.WELL) && aim != null && Gesture.again(p) > 0) c = again(p);
        else if (p == Page.WIND) c = Component.translatable("runo.mode.wind", Gesture.wind, runo.core.HeightMath.STRONGEST);
        else if (Gesture.sowing()) c = Component.translatable("runo.mode.grove." + (Gesture.grove - 1)).append("  ").append(Component.literal("× " + Gesture.rows().size()).withStyle(ChatFormatting.GRAY));
        else if (Gesture.laying() && Gesture.rows().size() > 1) {
            int[] n = Gesture.rowCount();
            c = Component.literal(n[1] == 1 || n[0] == 1 ? "× " + n[0] * n[1] : n[0] + " × " + n[1]).append("  ").append(Component.translatable("runo.hud.gap", Gesture.gap).withStyle(ChatFormatting.GOLD)).append("  ")
                    .append(Component.translatable("runo.hud.pull", number(n[0] * n[1] * ClientBook.plan.size())).withStyle(ChatFormatting.GRAY));
        } else if (p == Page.PLATE && !ClientBook.plan.isEmpty()) {
            var s = ClientBook.planSize;
            var m = Component.translatable("runo.hud.area", s.getX(), s.getZ(), s.getY());
            if (Gesture.turn > 0) m.append(" · ").append(Component.translatable("runo.mode.turn", Gesture.turn * 90));
            if (Gesture.mirror) m.append(" · ").append(Component.translatable("runo.mode.mirror"));
            c = m;
        } else if (p == Page.PLAIN && aim != null) {
            c = Component.literal("y " + (Gesture.dragging() && Gesture.start() != null ? Gesture.start() : aim.getBlockPos()).getY());
            if (Gesture.plain > 0) c = Modes.of(p).get(Gesture.plain).name().copy().append(Component.literal("  ").append(c).withStyle(ChatFormatting.GRAY));
            c = c.copy().append(spared());
        }
        else if (p == Page.MOSS && aim != null) c = switch (Gesture.moss) {
            case runo.core.Op.BY_HEIGHT -> Component.translatable("runo.mode.moss.1").append(Component.literal("  y " + Gesture.range[0] + " – " + Gesture.range[1]).withStyle(ChatFormatting.GRAY));
            case runo.core.Op.BY_SLOPE -> Component.translatable("runo.mode.moss.2").append(Component.literal("  " + runo.core.Op.steep(Gesture.view(aim.getBlockPos()), aim.getBlockPos()) + "°").withStyle(ChatFormatting.GRAY));
            case runo.core.Op.FADE -> {
                if (!Gesture.dragging() || Gesture.start() == null) yield Component.translatable("runo.mode.moss.4").append("  ").append(mix());
                yield Component.literal(String.valueOf((int) Math.round(Math.sqrt(Gesture.start().distSqr(aim.getBlockPos()))))).append("  ").append(mix());
            }
            case runo.core.Op.ONLY -> Component.translatable("runo.hud.only", (Gesture.touched == null ? Gesture.seen(aim.getBlockPos()) : Gesture.touched).getBlock().getName());
            default -> Gesture.seen(aim.getBlockPos()).getBlock().getName(); // many look the same from here
        };
        // How far down it goes, where one points: the ones that are pulled and the river say it already, and one layer needs no counting.
        if (Gesture.deep > 1 && !((p.pulls() || p == Page.RIVER) && Gesture.dragging())) {
            var deep = Component.translatable("runo.hud.depth", Gesture.deep);
            c = c == null ? deep : c.copy().append("  ").append(deep.withStyle(ChatFormatting.GRAY));
        }
        // On a small screen what the book says comes up to here: then a hint that nobody is waiting for gives way.
        int said = h - 86 - LIFT - 13 * (saying() - 1);
        if (c != null && (Gesture.dragging() || said >= h / 2 + 24)) center(g, mc.font, c, w / 2, h / 2 + 12, 0xFFF0C0, 0.95f);
        // The hints go away after a while, and the molds are easily missed: the way to them stays, for as long as no path is begun.
        int y = h / 2 + (Gesture.fades() ? Lines.plain() ? 25 : 45 : Gesture.stuff().isEmpty() || p == Page.RIVER ? 25 : 45);
        var does = Lines.strung(p) ? Lines.does() : Gesture.fades() && aim != null ? Component.translatable(Lines.plain() ? "runo.hud.fade.few" : Gesture.dragging() ? "runo.hud.fade.wheel" : "runo.hud.fade") : null;
        if (does != null) {
            if (said >= y + 11) center(g, mc.font, does, w / 2, y, 0xFFE08A, 0.9f);
        } else if (p == Page.TRAIL && Config.HINTS.get() && Gesture.middle.size() <= 1 && !Modes.isOpen()) {
            if ((saying() == 0 ? h - 78 : said) >= y + 11) center(g, mc.font, Component.translatable(ClientBook.mold() == null ? "runo.hud.mold.plain" : "runo.hud.mold", molds()), w / 2, y, 0xE6D8B4, 0.8f);
        }
        if ((Gesture.mixes(p) || p == Page.TRAIL) && ClientBook.book != null && (Gesture.dragging() || said >= h / 2 + 42)) { // what it says is not to be read through the blocks
            var pal = p == Page.COMPASS || p == Page.TRAIL || p == Page.SLOPE ? Gesture.stuff() : p == Page.SEED && Gesture.sown == runo.core.Op.FELL ? List.<net.minecraft.world.level.block.state.BlockState>of() : ClientBook.mix();
            int band = pal.size() > 1 ? Gesture.band() : -1;
            var kinds = runo.core.Mix.kinds(pal);
            if (band >= 0) band = kinds.indexOf(pal.get(band));
            if (band >= 0) { // the one that belongs here
                int x = w / 2 - kinds.size() * 9 + band * 18;
                g.fill(x - 2, h / 2 + 22, x + 18, h / 2 + 42, 0xC0FFD060);
                g.fill(x - 1, h / 2 + 23, x + 17, h / 2 + 41, 0xB0241810);
            }
            for (int i = 0; i < kinds.size(); i++) {
                var one = new ItemStack(kinds.get(i).getBlock(), runo.core.Mix.parts(pal, kinds.get(i)));
                g.renderItem(one, w / 2 - kinds.size() * 9 + i * 18, h / 2 + 24);
                g.renderItemDecorations(mc.font, one, w / 2 - kinds.size() * 9 + i * 18, h / 2 + 24);
            }
        }
    }

    /** How many blocks what is about to be drawn does without, for being hollow. */
    private static Component spared() {
        return Gesture.spared == 0 ? Component.empty() : Component.literal("  ").append(Component.translatable("runo.hud.spared", number(Gesture.spared))).withStyle(ChatFormatting.GREEN);
    }

    /** What a click does without pulling. */
    private static Component again(Page p) {
        return Component.translatable("runo.hud.again", (p == Page.WELL ? "-" : "+") + Gesture.again(p)).withStyle(ChatFormatting.GRAY);
    }

    /** The height the water comes to and how much of it there is, in red when the book cannot hold that many; and why it does not rise more. */
    private static Component tide(runo.core.Tide t) {
        int n = Gesture.ghost.size(), most = ClientBook.most();
        if (n == 0) return Component.translatable(t.surface.isEmpty() ? "runo.hud.tide.none" : "runo.hud.tide.same");
        var c = Component.translatable(t.falls ? "runo.hud.tide.fall" : "runo.hud.tide.fill", t.level).append(Component.literal("  "))
                .append(Component.translatable("runo.hud.pull", number(n)).withStyle(n > most ? ChatFormatting.RED : ChatFormatting.GRAY));
        return t.gate == null ? c : c.append(Component.literal("  ")).append(Component.translatable("runo.hud.tide.gate").withStyle(ChatFormatting.GOLD));
    }

    /** Of a line, how long it is, how high the point that is touched stands and, when it is in the hand, how many blocks it takes. */
    private static Component strung(Page p) {
        var c = Component.empty();
        if (Lines.now().size() > 1) c.append(p == Page.COMPASS && Gesture.shape() == runo.core.Shape.Kind.WALL ? Component.literal(walked() + 1 + " × " + Gesture.tall()) : Component.translatable("runo.hud.trail", walked())).append("  ");
        if (Lines.mix() > 0) c.append(mix()).append("  ");
        int high = Lines.high();
        if (high != 0) c.append(Component.translatable("runo.hud.height", (high > 0 ? "+" : "") + high).withStyle(ChatFormatting.GOLD)).append("  ");
        if (!Lines.inHand()) return c;
        if (Gesture.middle.size() < 2) return high != 0 ? c : Modes.of(p).get(Modes.at(p)).name();
        if (p == Page.TRAIL) c.append(bent());
        if (Lines.sheet() && Gesture.tall() != 0) c.append(Component.translatable(Gesture.tall() > 0 ? "runo.hud.sheet.out" : "runo.hud.sheet.in", Math.abs(Gesture.tall()))).append("  ");
        if (p == Page.RIVER) c.append(Component.translatable("runo.hud.depth", Gesture.amount())).append("  ");
        int n = Gesture.ghost.size();
        return c.append(Component.translatable("runo.hud.pull", number(n)).withStyle(n > ClientBook.most() ? ChatFormatting.RED : ChatFormatting.GRAY));
    }

    /** How much the blocks of a gradient run into each other. */
    private static net.minecraft.network.chat.MutableComponent mix() {
        return Component.translatable("runo.hud.mix", Gesture.blend, runo.core.Blend.MOST).withStyle(ChatFormatting.GREEN);
    }

    /** What holds the bridge up. */
    private static Component bent() {
        int by = Gesture.arch();
        if (runo.core.Op.span(Gesture.way) != runo.core.Op.BRIDGE) return Component.empty();
        if (by == 0 && ClientBook.mold() != null) return Component.empty(); // that is told by its mold
        return (by == 0 ? Component.translatable("runo.hud.trail.piers") : Component.translatable(by > 0 ? "runo.hud.trail.arch" : "runo.hud.trail.hangs", Math.abs(by))).append(Component.literal("  "));
    }

    /** Blocks from one end of the trail to the other, along it. */
    private static int walked() {
        double l = 0;
        var way = Lines.now();
        for (int i = 1; i < way.size(); i++) l += way.get(i).distanceTo(way.get(i - 1));
        return (int) Math.round(l);
    }

    /** The size of the shape being drawn, and how many blocks it asks for; in red when the book cannot hold that many. */
    private static Component measured() {
        var d = Gesture.end().subtract(Gesture.start());
        var k = Gesture.shape();
        int r = Gesture.across() * 2 + 1, n = Gesture.ghost.size(), most = ClientBook.most();
        var c = switch (k) {
            case LINE, SHEET -> Component.literal(String.valueOf(Gesture.across())).append(Gesture.tall() == 0 ? "" : (Gesture.tall() > 0 ? "  +" : "  ") + Gesture.tall());
            case WALL -> Component.literal(Gesture.across() + 1 + " × " + Gesture.tall());
            case FLOOR, BOX -> Component.translatable("runo.hud.area", Math.abs(d.getX()) + 1, Math.abs(d.getZ()) + 1, Gesture.tall());
            default -> Component.translatable("runo.hud.area", r, r, Gesture.tall());
        };
        return c.append(Component.literal("  ")).append(Component.translatable("runo.hud.pull", number(n)).withStyle(n > most ? ChatFormatting.RED : ChatFormatting.GRAY));
    }

    // ---- the bill

    private static void bill(GuiGraphics g, Font f, int w, int h) {
        var b = ClientBook.bills;
        int foot = billTop = h * 11 / 20;
        if (b == null) return;
        var list = Component.translatable("runo.hud.blocks", key(Keys.BLOCKS));
        var tasks = ClientBook.queue.tasks();
        least = 0;
        if (b.slot() < 0) {
            if (!tasks.isEmpty()) works(g, f, w, foot, tasks, list);
            return;
        }
        int most = Mth.clamp((h - 150) / ROW, 1, 5);
        if (tasks.isEmpty()) {
            drawing(g, f, w, foot, b, list, true, most, true);
            return;
        }
        // Two panels, one over the other. Where they do not fit, first fewer blocks are named, then the one below says less, and only then they come down.
        int rows = most, low = foot;
        boolean brief = false;
        while (true) {
            least = 0;
            int under = strip(g, f, w, foot, tasks, brief, false) + 3, need = drawing(g, f, w, foot, b, list, false, rows, false) + under + 4;
            if (need <= foot) break;
            if (rows > (brief ? 0 : 1)) rows--;
            else if (!brief) {
                brief = true;
                rows = most;
            } else {
                low = need;
                break;
            }
        }
        drawing(g, f, w, low - strip(g, f, w, low, tasks, brief, false) - 3, b, list, false, rows, true);
        strip(g, f, w, low, tasks, brief, true);
    }

    /** How wide the panel has to be at least, for there is another one under it; and then how wide it is. */
    private static int least;

    /** The drawing at hand: what it will take, and what can be done with it. With at most that many blocks by name. Returns how high it is. */
    private static int drawing(GuiGraphics g, Font f, int w, int foot, ToClient.Bills b, Component list, boolean alone, int most, boolean paint) {
        boolean free = ClientBook.free(); // then nothing is asked for, so there is only how much goes out and comes in
        var missing = free ? List.<ToClient.Line>of() : b.lines().stream().filter(l -> l.missing() > 0).toList();
        if (b.halted() >= 0) { // it was a work until now: what matters is what it lacks, and how it goes on
            return going(g, f, w, foot, Component.translatable("runo.hud.halted", b.halted()), true, b.halted() / 100f, "", "", Component.translatable("runo.hud.resume", key(Keys.EXECUTE)), missing, null, null, list, Math.min(most, 3), paint);
        }
        // As wide as the names ask for, and with no more of them than there is room for above the bar.
        int rows = Math.min(most, missing.size()), more = rows == 0 ? 0 : missing.size() - rows;
        boolean bad = !missing.isEmpty();
        var lacks = lacks(missing);
        var go = Component.translatable(alone ? "runo.hud.execute" : "runo.hud.enqueue", key(Keys.EXECUTE));
        var drop = Component.translatable("runo.hud.clear", key(Keys.CLEAR));
        var few = Component.translatable("runo.hud.blocks.few", key(Keys.BLOCKS));
        var cuts = Component.translatable("runo.bill.cuts", number(b.cuts()));
        var fills = Component.translatable("runo.bill.fills", number(b.fills()));
        int spared = ClientBook.drafts[b.slot()].spared();
        var saves = Component.translatable("runo.hud.spared", number(spared));
        int pw = least = Math.max(Math.max(least, spared == 0 ? 0 : Math.min(f.width(saves) + 22, w / 3)), bad ? wide(f, w, missing, rows, list, lacks) : 108), x = w - pw - 6;
        boolean oneRow = f.width(go) + f.width(drop) + 18 <= pw, side = f.width(cuts) + f.width(fills) + 38 <= pw;
        int ph = (free ? 9 : 28) + (side ? 11 : 22) + (b.moves() > 0 ? 10 : 0) + (spared > 0 ? 10 : 0) + (bad ? 31 + rows * ROW + (more > 0 ? 9 : 0) : free && b.lines().isEmpty() ? 0 : 10) + (oneRow ? 14 : 24), y = Math.max(4, foot - ph);
        if (!paint) return ph;
        billTop = y;
        panel(g, x, y, pw, ph);
        g.drawString(f, go, x + 6, y + ph - (oneRow ? 12 : 22), 0xFFC94A, false);
        g.drawString(f, drop, oneRow ? x + pw - 6 - f.width(drop) : x + 6, y + ph - 12, 0xB89A5A, false);
        int cy = y + 6;
        if (bad) { // the first thing to be seen is what is not there, and what can be done about it
            fit(g, f, lacks, x + 6, cy, pw - 12, 1, 0xFF9A80);
            cy = rows == 0 ? cy + 15 : missing(g, f, missing, rows, x, cy + 12, pw);
            fit(g, f, list, x + 6, cy, pw - 12, 1, 0xFFC94A);
            g.fill(x + 6, cy + 11, x + pw - 6, cy + 12, 0x40B89A5A);
            cy += 16;
        }
        square(g, x + 6, cy, 0xFFFF4B3A);
        g.drawString(f, cuts, x + 16, cy, 0xEFE0BD, false);
        if (!side) cy += 11;
        int fx = side ? x + pw - 6 - f.width(fills) : x + 16;
        square(g, fx - 10, cy, 0xFF6FC3FF);
        g.drawString(f, fills, fx, cy, 0xEFE0BD, false);
        cy += 11;
        if (b.moves() > 0) {
            square(g, x + 6, cy, 0xFFB893DC);
            g.drawString(f, Component.translatable("runo.bill.moves", number(b.moves())), x + 16, cy, 0xEFE0BD, false);
            cy += 10;
        }
        if (spared > 0) { // a square with nothing in it
            square(g, x + 6, cy, 0xFF9BE07A);
            g.fill(x + 8, cy + 2, x + 11, cy + 5, 0xFF241810);
            fit(g, f, saves, x + 16, cy, pw - 22, 1, 0x9BE07A);
            cy += 10;
        }
        if (free) {
            if (!b.lines().isEmpty()) fit(g, f, few, x + 6, cy, pw - 12, 1, 0xB89A5A);
            return ph;
        }
        boolean poor = b.power() < b.energy();
        meter(g, x + 6, cy + 1, pw - 12, b.energy() == 0 ? 1 : (float) Math.min(1, (double) b.power() / b.energy()), poor ? 0xFFFF6A4A : 0xFFFFC94A);
        g.drawString(f, number(b.energy()) + " FE", x + 6, cy + 8, poor ? 0xFF9A80 : 0xCDB688, false);
        var have = number(b.power());
        g.drawString(f, have, x + pw - 6 - f.width(have), cy + 8, poor ? 0xFF9A80 : 0x9A8A6A, false);
        if (bad) return ph;
        cy += 19;
        var ok = Component.translatable("runo.bill.ok");
        g.drawString(f, ok, x + 6, cy, 0x9BE07A, false);
        if (!b.lines().isEmpty()) fit(g, f, few, x + pw - 6 - Math.min(f.width(few), pw - 20 - f.width(ok)), cy, pw - 20 - f.width(ok), 1, 0xB89A5A);
        return ph;
    }

    /** How that work stands, in few words. */
    static Component stands(ToClient.Task t) {
        var st = Job.Status.values()[Mth.clamp(t.status(), 0, Job.Status.values().length - 1)];
        if (t.kept()) return Component.translatable("runo.hud.queue.kept");
        if (t.aside() || st != Job.Status.WORKING) return Component.translatable("runo.status." + st.name().toLowerCase(Locale.ROOT));
        return Component.translatable(t.undo() ? "runo.hud.undoing" : "runo.hud.working", 100 * t.done() / t.total());
    }

    /** Of those that wait, the first that will not have enough when its turn comes. What is said of the one that stands still comes with its blocks. */
    private static int shortOf(List<ToClient.Task> tasks, @Nullable ToClient.Task but) {
        for (int i = 0; i < tasks.size(); i++) if (tasks.get(i) != but && (tasks.get(i).kinds() > 0 || tasks.get(i).tired())) return i;
        return -1;
    }

    /** How many come after it, and the key that shows them. */
    @Nullable
    private static Component more(List<ToClient.Task> tasks) {
        return tasks.size() == 1 ? null : Component.translatable("runo.hud.queue", tasks.size() - 1).append(" (" + key(Keys.BLOCKS) + ")");
    }

    /** What is being done and what waits, with no drawing at hand. */
    private static void works(GuiGraphics g, Font f, int w, int foot, List<ToClient.Task> tasks, Component list) {
        var now = ClientBook.task();
        var t = now == null ? tasks.get(0) : now;
        boolean stands = now == null || t.status() != Job.Status.WORKING.ordinal();
        var missing = stands ? t.lines().stream().filter(l -> l.missing() > 0).limit(3).toList() : List.<ToClient.Line>of();
        int which = shortOf(tasks, stands ? t : null);
        var act = Component.translatable("runo.hud.cancel", key(Keys.CANCEL));
        var lacks = which < 0 ? null : new Lacking(tasks.get(which), which + 1);
        for (int rows = 3; ; rows--) {
            boolean fits = rows == 1 || going(g, f, w, foot, stands(t), stands, 0, " ", number(t.total()) + " / " + number(t.total()), act, missing, more(tasks), lacks, list, rows, false) <= foot - 4;
            least = 0;
            if (!fits) continue;
            going(g, f, w, foot, stands(t), stands, (float) t.done() / t.total(), number(t.done()) + " / " + number(t.total()), number(t.total()) + " / " + number(t.total()),
                    act, missing, more(tasks), lacks, list, rows, true);
            return;
        }
    }

    /** The same in short, under a drawing that has more to say; and in brief, only how far it is and how many come after it. Returns how high it is. */
    private static int strip(GuiGraphics g, Font f, int w, int foot, List<ToClient.Task> tasks, boolean brief, boolean paint) {
        var now = ClientBook.task();
        var t = now == null ? tasks.get(0) : now;
        boolean stands = now == null || t.status() != Job.Status.WORKING.ordinal();
        var says = stands(t);
        var more = more(tasks);
        var act = Component.translatable("runo.hud.cancel", key(Keys.CANCEL));
        int which = shortOf(tasks, stands && t.kinds() == 0 ? t : null), widest = Mth.clamp(w / 4 + 8, 108, 168);
        if (more != null && (brief || 20 + f.width(says) + f.width(more) > Math.max(least, widest))) more = Component.literal("+" + (tasks.size() - 1) + " (" + key(Keys.BLOCKS) + ")");
        int side = more == null ? 0 : f.width(more) + 8;
        var lacks = which < 0 ? null : new Lacking(tasks.get(which), which + 1);
        int pw = Math.max(least, Math.min(12 + Math.max(brief ? 0 : f.width(act), Math.max(f.width(says) + side, brief || lacks == null ? 0 : lacks.wide(f))), widest)), ph = brief ? 23 : 36 + (lacks == null ? 0 : 11);
        least = pw;
        if (!paint) return ph;
        int x = w - pw - 6, y = foot - ph;
        panel(g, x, y, pw, ph);
        fit(g, f, says, x + 6, y + 5, pw - 12 - side, 1, stands ? 0xFF9A80 : 0xFFE6A0);
        if (more != null) g.drawString(f, more, x + pw - 6 - f.width(more), y + 5, brief && lacks != null ? 0xFF9A80 : 0xCDB688, false);
        meter(g, x + 6, y + 16, pw - 12, (float) t.done() / t.total(), 0xFFFFC94A);
        if (brief) return ph;
        if (lacks != null) lacks.draw(g, f, x + 6, y + 23, pw - 12);
        fit(g, f, act, x + 6, y + ph - 12, pw - 12, 1, 0xB89A5A);
        return ph;
    }

    /** One of the queue that will lack something: which one, how much, and of what, by its picture and by its name where there is room for it. */
    private record Lacking(ToClient.Task t, int place) {
        private Component says() {
            return t.kinds() == 0 ? Component.translatable("runo.hud.queue.tired", place) : Component.translatable("runo.hud.queue.lacks", place, number(t.lacks()));
        }

        private Component of() {
            return t.lack() == Items.AIR ? Component.translatable("runo.bill.loose") : new ItemStack(t.lack()).getHoverName();
        }

        private String others() {
            return t.kinds() > 1 ? "+" + (t.kinds() - 1) : "";
        }

        int wide(Font f) {
            int bare = f.width(says()) + (t.kinds() == 0 ? 0 : 13) + (others().isEmpty() ? 0 : f.width(others()) + 3), named = bare + f.width(of());
            return t.kinds() == 0 || named > 156 ? bare : named;
        }

        void draw(GuiGraphics g, Font f, int x, int y, int room) {
            int tail = t.kinds() == 0 ? 0 : 13 + (others().isEmpty() ? 0 : f.width(others()) + 3), at = x + Math.min(f.width(says()), room - tail);
            fit(g, f, says(), x, y, room - tail, 1, 0xFF9A80);
            if (t.kinds() == 0) return;
            g.pose().pushPose();
            g.pose().translate(at + 3, y - 1, 0);
            g.pose().scale(0.6f, 0.6f, 0.6f);
            item(g, t.lack() == Items.AIR ? ItemStack.EMPTY : new ItemStack(t.lack()), 0, 0);
            g.pose().popPose();
            at += 15;
            int left = x + room - at - (others().isEmpty() ? 0 : f.width(others()) + 3);
            if (f.width(of()) * 0.8f <= left) {
                fit(g, f, of(), at, y, left, 1, 0xFF9A80);
                at += Math.min(left, f.width(of())) + 3;
            }
            g.drawString(f, others(), at, y, 0xFF9A80, false);
        }
    }

    /** A work under way, or one that had to stop: how far it is, what it lacks, and what its key does now. And, under it, what comes after it. Returns how high it is. */
    private static int going(GuiGraphics g, Font f, int w, int foot, Component says, boolean bad, float k, String at, String end, Component act, List<ToClient.Line> missing, @Nullable Component more, @Nullable Lacking lacks, Component list, int most, boolean paint) {
        int rows = Math.min(most, missing.size()), notes = 0;
        int pw = Math.max(missing.isEmpty() ? 108 : wide(f, w, missing, rows, list, says), 12 + Math.max(f.width(says), f.width(end) + 10 + f.width(act))); // as wide as at the end, not to grow on the way
        if (more != null || lacks != null) {
            notes = (more == null ? 0 : 1) + (lacks == null ? 0 : 1);
            pw = Math.max(pw, Math.min(12 + Math.max(more == null ? 0 : f.width(more), lacks == null ? 0 : lacks.wide(f)), Mth.clamp(w / 4 + 8, 108, 168)));
        }
        pw = least = Math.max(pw, least);
        int x = w - pw - 6, ph = 38 + (missing.isEmpty() ? 0 : 16 + rows * ROW + (missing.size() > rows ? 9 : 0)) + (notes == 0 ? 0 : 3 + notes * 10), y = Math.max(4, foot - ph);
        if (!paint) return ph;
        billTop = y;
        panel(g, x, y, pw, ph);
        g.drawString(f, says, x + 6, y + 6, bad ? 0xFF9A80 : 0xFFE6A0, false);
        meter(g, x + 6, y + 18, pw - 12, k, 0xFFFFC94A);
        if (notes > 0) {
            int cy = y + ph - 16 - notes * 10;
            g.fill(x + 6, cy - 1, x + pw - 6, cy, 0x40B89A5A);
            cy += 2;
            if (more != null) fit(g, f, more, x + 6, cy, pw - 12, 1, 0xCDB688);
            if (lacks != null) lacks.draw(g, f, x + 6, more == null ? cy : cy + 10, pw - 12);
        }
        if (!missing.isEmpty()) {
            int cy = missing(g, f, missing, rows, x, y + 27, pw);
            fit(g, f, list, x + 6, cy, pw - 12, 1, 0xFFC94A);
        }
        g.drawString(f, act, at.isEmpty() ? x + 6 : x + pw - 6 - f.width(act), y + ph - 12, 0xFFC94A, false);
        if (!at.isEmpty()) {
            g.drawString(f, at, x + 6, y + ph - 12, 0xCDB688, false);
            return ph;
        }
        var drop = Component.translatable("runo.hud.clear", key(Keys.CLEAR));
        if (f.width(act) + f.width(drop) + 18 <= pw) g.drawString(f, drop, x + pw - 6 - f.width(drop), y + ph - 12, 0xB89A5A, false);
        return ph;
    }

    /** As wide as the names of the blocks ask for, up to a quarter of the screen. */
    private static int wide(Font f, int w, List<ToClient.Line> missing, int rows, Component... more) {
        int pw = 108;
        for (int i = 0; i < rows; i++) pw = Math.max(pw, f.width(called(missing.get(i).item())) + 31);
        for (var c : more) pw = Math.max(pw, f.width(c) + 12);
        return Math.min(pw, Mth.clamp(w / 4 + 8, 108, 168));
    }

    /** How many blocks are missing, and of how many kinds when it is not only one. */
    private static Component lacks(List<ToClient.Line> missing) {
        var n = number(missing.stream().mapToLong(ToClient.Line::missing).sum());
        return missing.size() == 1 ? Component.translatable("runo.hud.missing", n) : Component.translatable("runo.hud.missing.kinds", n, missing.size());
    }

    /** The first of what is missing, one under the other. Returns where they end. */
    private static int missing(GuiGraphics g, Font f, List<ToClient.Line> missing, int rows, int x, int y, int pw) {
        for (int i = 0; i < rows; i++) {
            var l = missing.get(i);
            item(g, l.item(), x + 5, y + 1);
            fit(g, f, called(l.item()), x + 25, y, pw - 31, 1, 0xEFE0BD);
            g.drawString(f, Component.translatable("runo.bill.missing", number(l.missing())), x + 25, y + 10, l.craftable() ? 0xFFE6A0 : 0xFF9A80, false);
            y += ROW;
        }
        if (missing.size() <= rows) return y + 3;
        g.drawString(f, "+" + (missing.size() - rows), x + 6, y, 0xCDB688, false);
        return y + 12;
    }

    /** The name of what a line of the bill asks for: many blocks look the same when they are this small. */
    static Component called(ItemStack s) {
        return s.isEmpty() ? Component.translatable("runo.bill.loose") : s.getHoverName();
    }

    /** Words in the room there is for them: smaller when they are long, and only then cut short. */
    static void fit(GuiGraphics g, Font f, Component c, int x, int y, int room, float most, int rgb) {
        float k = Mth.clamp((float) room / Math.max(1, f.width(c)), 0.6f, most);
        var words = c.getVisualOrderText();
        if (f.width(c) * k > room + 0.5f) words = Language.getInstance().getVisualOrder(FormattedText.composite(f.substrByWidth(c, (int) (room / k) - f.width("…")), FormattedText.of("…")));
        g.pose().pushPose();
        g.pose().translate(x, y + (1 - k) * 4, 0);
        g.pose().scale(k, k, 1);
        g.drawString(f, words, 0, 0, rgb, false);
        g.pose().popPose();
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

    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, PANEL);
        g.fill(x, y + 1, x + 1, y + h - 1, PANEL);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, PANEL);
        g.fill(x + 2, y, x + w - 2, y + 1, EDGE);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, EDGE);
    }

    // ---- what the buttons do

    private static String capital(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    private static String key(KeyMapping k) {
        return Words.key(k).getString();
    }

    /** The keys that open the molds of the trail. */
    private static String molds() {
        return capital(key(Minecraft.getInstance().options.keyShift)) + " + " + key(Keys.MODE);
    }

    /** Xaero's minimap lives in the upper left corner: the hints go to the other side, above the bill. */
    private static final boolean MINIMAP = net.minecraftforge.fml.ModList.get().isLoaded("xaerominimap") || net.minecraftforge.fml.ModList.get().isLoaded("xaerominimapfair");
    private static int billTop;

    /** What this page does, beside the view and away from the chat and the book. It leaves once it had time to be read. */
    private static void hints(GuiGraphics g, Font f, int w, int h) {
        var p = ClientBook.page();
        double t = ClientBook.seconds - hintedAt;
        boolean some = Minecraft.getInstance().player != null && ClientBook.draftAt(Minecraft.getInstance().player.blockPosition()) != null;
        boolean wields = ClientBook.wields(), bare = ClientBook.book.bare() || wields;
        boolean points = !bare && Lines.strung(p) && (Lines.inHand() || Lines.lit != null);
        boolean reaping = Gesture.reaping() || p == Page.PLUMB && Gesture.fold > 0 || points || Gesture.fades(); // turned round, it is another tool
        if (p != hinted || some && !drawn || bare != bared || wields != wielded || reaping != turned) { // with the first thing drawn there is something new to tell
            hinted = p;
            bared = bare;
            wielded = wields;
            turned = reaping;
            drawn = some;
            hintedAt = ClientBook.seconds;
            return;
        }
        drawn = some;
        float a = (float) Math.min(1, Math.min(t * 5, (14 - t) * 1.5));
        if (p == null && !bare || a < 0.05f) return;
        int room = Math.min(170, w / 4);
        var rows = new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for (var part : Words.hints("runo.hint." + (wields ? "tools" : bare ? "hand" : p == Page.COMPASS && Lines.sheet() ? "sheet" : points ? "points" : Gesture.fades() ? "fade" : reaping ? p == Page.PLUMB ? "mirror" : "reap" : p == Page.PLATE && Gesture.grove > 0 ? "grove" : p == Page.SLOPE && Gesture.ramp > 0 ? "steps" : p.name().toLowerCase(Locale.ROOT)))) rows.addAll(f.split(Component.literal(part), room));
        if (bare && Spyglass.ready()) for (var part : Words.hints("runo.hint.far")) rows.addAll(f.split(Component.literal(part), room));
        if (p == Page.PLATE) rows.addAll(f.split(Component.translatable("runo.hud.plate", key(Keys.MODE)), room));
        if (p == Page.MOSS || p == Page.SEED) rows.addAll(f.split(Component.translatable("runo.hud.choose", capital(key(Minecraft.getInstance().options.keyShift)) + " + " + key(Keys.MODE)), room));
        if (p == Page.TRAIL && !points) rows.addAll(f.split(Component.translatable("runo.hud.molds", molds()), room));
        if (p == Page.TRAIL && runo.core.Op.span(Gesture.way) == runo.core.Op.BRIDGE) rows.addAll(f.split(Component.translatable("runo.hud.bend"), room));
        if (p == Page.COMPASS && !points) rows.addAll(f.split(Component.translatable("runo.hud.shape", key(Keys.MODE)), room));
        if (p == Page.PEBBLE) rows.addAll(f.split(Component.translatable("runo.hud.sculpt", key(Keys.MODE)), room));
        if (p == Page.SPROUT || p == Page.WELL) rows.addAll(f.split(Component.translatable(Gesture.whole(p) ? "runo.hud.brush" : "runo.hud.whole", key(Keys.MODE)), room));
        if (p == Page.WIND) rows.addAll(f.split(Component.translatable("runo.hud.strength", key(Keys.MODE), capital(key(Minecraft.getInstance().options.keyShift)) + " + " + key(Keys.MODE)), room));
        if (Modes.of(p).size() > 1) rows.addAll(f.split(Component.translatable(Gesture.raises(p) ? "runo.hud.husk" : "runo.hud.modes", key(Keys.MODE)), room));
        if (p != null && p.op != null && some) rows.addAll(f.split(Component.translatable("runo.hud.rub", capital(key(Minecraft.getInstance().options.keyAttack))), room));
        rows.addAll(f.split(Component.translatable("runo.hud.undo", key(Keys.UNDO)).append("  ").append(Component.translatable("runo.hud.redo", Words.redo())), room));
        rows.addAll(f.split(Component.translatable("runo.hud.close", key(Keys.BOOK)), room));
        int wide = rows.stream().mapToInt(f::width).max().orElse(0), y = Math.max(20, h * 2 / 5 - rows.size() * 10), o = (int) (a * 255) << 24;
        int x = MINIMAP ? w - wide - 18 : 4;
        if (MINIMAP && (y = billTop - 6 - rows.size() * 10) < 18) return; // a long bill has more to say
        g.fill(x, y - 16, x + wide + 10, y + rows.size() * 10 + 2, (int) (a * 0x70) << 24 | 0x140C0A);
        g.fill(x, y - 16, x + 1, y + rows.size() * 10 + 2, o | 0xFFC94A);
        g.drawString(f, bare ? Component.literal(capital(Component.translatable("runo.hud.by_hand").getString())) : ClientBook.stackOf(ClientBook.book.page()).getHoverName(), x + 5, y - 12, o | 0xFFE6A0, true);
        for (var r : rows) {
            g.drawString(f, r, x + 5, y, o | 0xE6D8B4, true);
            y += 10;
        }
    }

    // ---- words

    /** How many lines of it are still to be seen. */
    private static int saying() {
        return (int) ClientBook.said.stream().filter(s -> ClientBook.seconds - s.at() < 3.9).count();
    }

    private static void said(GuiGraphics g, Font f, int w, int h) {
        int y = h - 86 - LIFT; // above the line where the game and other mods write their own notices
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

    static void center(GuiGraphics g, Font f, @Nullable Component c, int x, int y, int rgb, float a) {
        if (c == null || a < 0.04f) return;
        int tw = f.width(c), o = (int) (a * 255) << 24;
        g.fill(x - tw / 2 - 4, y - 2, x + tw / 2 + 4, y + 10, (int) (a * 110) << 24 | 0x140C0A);
        g.drawString(f, c, x - tw / 2, y, o | rgb, true);
    }
}
