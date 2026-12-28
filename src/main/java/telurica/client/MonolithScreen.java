package telurica.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;
import telurica.block.MonolithBlockEntity;
import telurica.block.MonolithMenu;
import telurica.core.Job;

import java.util.Locale;

/** The stone: its tools, its heart, its charge, and how the work is going. */
public final class MonolithScreen extends AbstractContainerScreen<MonolithMenu> {
    private static final int GOLD = 0xFFFFE6A0, GRAY = 0xFFB9B6C2;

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

    private boolean working() {
        return menu.data.get(2) >= 0;
    }

    private Component stop() {
        return Component.translatable("telurica.screen.stop");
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
        for (int i = 0; i < MonolithBlockEntity.SLOTS; i++) {
            var s = menu.slots.get(i);
            boolean heart = i == MonolithBlockEntity.HEART;
            g.setColor(heart ? 0.75f : 0.5f, heart ? 0.45f : 0.48f, heart ? 0.3f : 0.55f, 1);
            g.blit(BookScreen.TEX, x + s.x - 1, y + s.y - 1, 300, 0, 18, 18, BookScreen.SHEET, BookScreen.SHEET);
            g.setColor(1, 1, 1, 1);
            if (!s.hasItem() && isHovering(s.x, s.y, 16, 16, mx, my)) setTooltipForNextRenderPass(font.split(Component.translatable(heart ? "telurica.screen.monolith.heart" : "telurica.screen.monolith.tools"), 180));
        }
        // idle: what to do; working: how it goes
        int status = Mth.clamp(menu.data.get(3), 0, Job.Status.values().length - 1);
        if (!working()) {
            int ty = y + 57;
            for (var l : font.split(Component.translatable("telurica.screen.monolith.idle"), 160)) {
                g.drawString(font, l, x + 8, ty, GRAY, false);
                ty += 9;
            }
        } else {
            boolean ok = status == Job.Status.WORKING.ordinal();
            g.drawString(font, ok ? Component.translatable("telurica.screen.monolith.working", menu.data.get(2) / 10) : Component.translatable("telurica.status." + Job.Status.values()[status].name().toLowerCase(Locale.ROOT)), x + 8, y + 58, ok ? GOLD : 0xFFFF9A80, false);
            Hud.meter(g, x + 8, y + 69, 160, menu.data.get(2) / 1000f, ok ? 0xFFFFC94A : 0xFFFF6A4A);
        }
        if (working()) {
            var s = stop();
            boolean over = overStop(mx, my);
            g.drawString(font, over ? s.copy().withStyle(net.minecraft.ChatFormatting.UNDERLINE) : s, x + 167 - font.width(s), y + 18, over ? 0xFFFF9A80 : 0xFFFFC94A, false);
        }
        g.drawString(font, Component.translatable("telurica.screen.monolith.side", menu.data.get(4), menu.data.get(4)), x + 8, y + 18, GRAY, false);
        int have = menu.data.get(0), most = Math.max(1, menu.data.get(1));
        Hud.meter(g, x + 8, y + 88, 160, (float) have / most, 0xFFFFC94A);
        if (isHovering(8, 86, 160, 8, mx, my)) setTooltipForNextRenderPass(Component.literal(Hud.number(have * 1000L) + " / " + Hud.number(most * 1000L) + " FE"));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (overStop(mx, my)) {
            Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, 0);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
