package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;
import runo.Config;
import runo.block.MonolithBlockEntity;
import runo.block.MonolithMenu;
import runo.core.Job;
import runo.core.Rack;

import java.util.Locale;

/** The stone: its tools, its heart, its charge, and how the work is going. */
public final class MonolithScreen extends AbstractContainerScreen<MonolithMenu> {
    private static final int LINK_X = 121, LINK_Y = 36;
    private static final int GOLD = 0xFFFFE6A0, GRAY = 0xFFB9B6C2;

    private final Pace pace = new Pace();

    public MonolithScreen(MonolithMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 187;
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics g, int mx, int my) {}

    /** The ways to the guide: what the stone does, and how to have it do more. */
    private java.util.List<Seal> seals() {
        var about = Seal.title(leftPos + 8, topPos + 5, title, "monolith.1");
        return working() ? java.util.List.of(about) : java.util.List.of(about, Seal.after(leftPos + 8, topPos + 18, side(), "monolith.10"));
    }

    private Component side() {
        return Component.translatable("runo.screen.monolith.side", menu.data.get(4), menu.data.get(4));
    }

    private boolean working() {
        return menu.data.get(2) >= 0;
    }

    private Component stop() {
        return Component.translatable("runo.screen.stop");
    }

    private boolean overStop(double mx, double my) {
        int w = font.width(stop());
        return working() && mx >= leftPos + 166 - w && mx < leftPos + 168 && my >= topPos + 16 && my < topPos + 28;
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        g.blit(BookScreen.TEX, x, y, 300, 140, 176, 100, BookScreen.SHEET, BookScreen.SHEET);
        g.blit(BookScreen.TEX, x, y + 99, 300, 20, 176, 88, BookScreen.SHEET, BookScreen.SHEET);
        g.drawString(font, title, x + 8, y + 5, GOLD, false);
        var own = new Rack(menu.slots.subList(0, Rack.SLOTS).stream().map(net.minecraft.world.inventory.Slot::getItem).toList(), -1);
        for (int i = 0; i < MonolithBlockEntity.SLOTS; i++) {
            var s = menu.slots.get(i);
            boolean heart = i == MonolithBlockEntity.HEART, glass = !heart && Rack.isGlass(s.getItem());
            g.setColor(heart ? 0.75f : glass ? 0.72f : 0.5f, heart ? 0.45f : glass ? 0.62f : 0.48f, heart || glass ? 0.3f : 0.55f, 1);
            g.blit(BookScreen.TEX, x + s.x - 1, y + s.y - 1, 300, 0, 18, 18, BookScreen.SHEET, BookScreen.SHEET);
            g.setColor(1, 1, 1, 1);
            if (s.hasItem()) continue;
            if (!heart) Pace.ghost(g, x + s.x, y + s.y, i, 0x676270);
            if (isHovering(s.x, s.y, 16, 16, mx, my)) setTooltipForNextRenderPass(font.split(heart ? Component.translatable("runo.screen.monolith.heart") : own.hasTools() ? Pace.free("monolith.glass") : Pace.free("monolith.glass").copy().append("\n").append(Component.translatable("runo.screen.monolith.tools").withStyle(net.minecraft.ChatFormatting.GRAY)), 180));
        }
        // idle: what to do; working: how it goes
        int status = Mth.clamp(menu.data.get(3), 0, Job.Status.values().length - 1);
        if (!working()) {
            int ty = y + 57;
            for (var l : font.split(Component.translatable("runo.screen.monolith.idle"), 160)) {
                g.drawString(font, l, x + 8, ty, GRAY, false);
                ty += 9;
            }
        } else {
            boolean ok = status == Job.Status.WORKING.ordinal();
            g.drawString(font, ok ? Component.translatable("runo.screen.monolith.working", menu.data.get(2) / 10) : Component.translatable("runo.status." + Job.Status.values()[status].name().toLowerCase(Locale.ROOT)), x + 8, y + 58, ok ? GOLD : 0xFFFF9A80, false);
            Hud.meter(g, x + 8, y + 69, 160, menu.data.get(2) / 1000f, ok ? 0xFFFFC94A : 0xFFFF6A4A);
            if (menu.data.get(6) > 0) g.drawString(font, Component.translatable("runo.screen.monolith.queue", menu.data.get(6)), x + 8, y + 77, GRAY, false);
        }
        supply(g, mx, my);
        boolean heart = menu.slots.get(MonolithBlockEntity.HEART).hasItem();
        int base = heart ? Config.HEART_SPEED.get() : Config.MONOLITH_SPEED.get();
        int wide = pace.draw(g, font, x + 167, y + 5, Config.speed(base, own.glasses()), Component.translatable("runo.screen.speed", "%s").getString(), GRAY, GOLD);
        if (isHovering(167 - wide, 3, wide, 11, mx, my))
            setTooltipForNextRenderPass(Pace.why(font, heart ? Component.translatable("runo.screen.monolith.heart") : title, base, own, own.hasTools() || ClientBook.book == null ? own : new Rack(ClientBook.book.tools(), ClientBook.book.lock())));
        if (working()) {
            var s = stop();
            boolean over = overStop(mx, my);
            g.drawString(font, over ? s.copy().withStyle(net.minecraft.ChatFormatting.UNDERLINE) : s, x + 167 - font.width(s), y + 18, over ? 0xFFFF9A80 : 0xFFFFC94A, false);
        }
        g.drawString(font, side(), x + 8, y + 18, GRAY, false);
        for (var s : seals()) {
            s.draw(g, GOLD, 0xFFC94A, mx, my);
            if (s.over(mx, my)) setTooltipForNextRenderPass(java.util.List.of(s.says()));
        }
        int have = menu.data.get(0), most = Math.max(1, menu.data.get(1));
        Hud.meter(g, x + 8, y + 88, 160, (float) have / most, 0xFFFFC94A);
        if (isHovering(8, 86, 160, 8, mx, my)) setTooltipForNextRenderPass(Component.literal(Hud.number(have * 1000L) + " / " + Hud.number(most * 1000L) + " FE"));
    }

    /** What feeds the stone, besides the chests beside it: lit when there is a network, red when it is tied to one that does not reach it. */
    private void supply(GuiGraphics g, int mx, int my) {
        int how = Mth.clamp(menu.data.get(5), 0, 4), x = leftPos + LINK_X, y = topPos + LINK_Y;
        boolean far = how == 3;
        if (how == 0) g.setColor(0.35f, 0.33f, 0.4f, 1);
        else if (far) g.setColor(1, 0.45f, 0.4f, 1);
        g.renderItem(new net.minecraft.world.item.ItemStack(runo.registry.ModRegistry.PAGES.get(runo.book.Page.LINK).get()), x, y);
        g.flush();
        g.setColor(1, 1, 1, 1);
        g.fill(x + 3, y + 18, x + 13, y + 19, how == 0 ? 0xFF4A4654 : far ? 0xFFFF6A4A : 0xFF8AE07A);
        if (isHovering(LINK_X, LINK_Y, 16, 19, mx, my)) setTooltipForNextRenderPass(font.split(Component.translatable("runo.screen.monolith.supply." + how), 180));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (var s : seals())
            if (s.over(mx, my)) {
                GuideScreen.over(s.place(), title);
                return true;
            }
        if (overStop(mx, my)) {
            Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, 0);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
