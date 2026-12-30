package runo.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.core.Rack;
import runo.core.Tempo;

import java.util.ArrayList;
import java.util.List;

/** How fast a work goes, and why: the two numbers over the places of a book or of a stone, one for what is broken and one for what is built, the reckoning behind them, and what a free place is for. */
final class Pace {
    /** What there is to be cut, and a block that stands for it: one for each kind of tool. */
    private record Ground(String name, BlockState block) {}

    private static final List<Ground> GROUND = List.of(new Ground("stone", Blocks.STONE.defaultBlockState()), new Ground("earth", Blocks.DIRT.defaultBlockState()), new Ground("wood", Blocks.OAK_LOG.defaultBlockState()));
    /** What shows in a free place, one after the other: it may be any of them. */
    private static final List<ItemStack> FITS = List.of(new ItemStack(Items.IRON_PICKAXE), Floating.GLASS, new ItemStack(Items.IRON_SHOVEL), Floating.GLASS, new ItemStack(Items.IRON_AXE), Floating.GLASS);
    private static final double RUN = 0.7, EACH = 2.4;
    /** What stands for the two of them: what is broken goes by the tools, and what is built by the hourglasses. */
    private static final ItemStack CUT = new ItemStack(Items.IRON_PICKAXE), PLACE = Floating.GLASS;
    /** How small the two numbers are, to have room beside a title; how far down the second is, or how far from the first where there is only one line for both. */
    private static final float SMALL = 2 / 3f;
    private static final int LINE = 8, ICON = 9, APART = 5;

    /** A number that runs to where it should be. */
    private static final class Run {
        private double from = -1, to = -1, since = -10;

        double now(double t, double pace) {
            if (to < 0) from = to = pace; // the screen has just opened
            else if (pace != to) {
                from = at(t);
                to = pace;
                since = t;
            }
            return at(t);
        }

        private double at(double t) {
            double k = Mth.clamp((t - since) / RUN, 0, 1);
            return Mth.lerp(1 - (1 - k) * (1 - k) * (1 - k), from, to);
        }

        float fresh(double t) {
            return (float) Mth.clamp(1 - (t - since) / (RUN * 2), 0, 1);
        }
    }

    private final Run cut = new Run(), place = new Run();

    /** How many blocks a second are broken there, and how many are placed, under it or {@code beside} it, with their end at {@code right}. Gives how wide the two are. */
    int draw(GuiGraphics g, Font f, int right, int y, boolean beside, Tempo tempo, Rack tools, int calm, int lit) {
        double t = Light.time();
        double best = 0;
        for (var x : GROUND) {
            var tool = tools.pick(x.block);
            if (tool != null) best = Math.max(best, Rack.bite(tool, x.block));
        }
        int w = line(g, f, right, beside ? y : y + LINE, PLACE, place, tempo.placing(), t, calm, lit);
        if (beside) return w + APART + line(g, f, right - w - APART, y, CUT, cut, tempo.cutting() * best, t, calm, lit);
        return Math.max(w, line(g, f, right, y, CUT, cut, tempo.cutting() * best, t, calm, lit));
    }

    private static int line(GuiGraphics g, Font f, int right, int y, ItemStack of, Run run, double pace, double t, int calm, int lit) {
        var text = Hud.number(Math.round(run.now(t, pace))) + "/s";
        int w = Mth.ceil(f.width(text) * SMALL);
        g.pose().pushPose();
        g.pose().translate(right - w, y, 0);
        g.pose().scale(SMALL, SMALL, 1);
        g.drawString(f, text, 0, 0, 0xFF000000 | Light.mix(calm & 0xFFFFFF, lit & 0xFFFFFF, run.fresh(t)), false);
        g.pose().popPose();
        Hud.small(g, of, right - w - ICON, y - 2, 0.5f);
        return w + ICON;
    }

    /** The reckoning, in lines: what each kind of ground is broken with, and how fast; and then how fast one builds, with what the hourglasses add to it. */
    static List<FormattedCharSequence> why(Font f, Component whose, Tempo tempo, int base, Rack places, Rack tools) {
        int glasses = places.glasses();
        var out = new ArrayList<FormattedText>();
        out.add(Component.translatable("runo.screen.pace.cut").withStyle(ChatFormatting.GOLD));
        for (var x : GROUND) {
            var tool = tools.pick(x.block);
            var name = Component.translatable("runo.screen.pace." + x.name);
            if (tool == null) out.add(name.withStyle(ChatFormatting.GRAY).append("  ").append(Component.translatable("runo.screen.pace.none").withStyle(ChatFormatting.RED)));
            else out.add(line(name, tempo.cutting() * Rack.bite(tool, x.block), (tool.isEmpty() ? Component.translatable("runo.screen.pace.hand") : Component.literal(f.plainSubstrByWidth(tool.getHoverName().getString(), 100))).withStyle(ChatFormatting.DARK_GRAY)));
        }
        out.add(Component.translatable("runo.screen.pace.place").withStyle(ChatFormatting.GOLD));
        out.add(line(Component.translatable("runo.screen.pace.all"), tempo.placing(), null));
        if (glasses > 0) {
            out.add(line(whose, base, null));
            out.add(line(Component.literal(glasses + " × ").append(Floating.GLASS.getHoverName().copy().withStyle(ChatFormatting.GRAY)), -1, Component.literal("+" + Hud.number(Math.round((Config.haste(glasses) - 1) * 100)) + "%").withStyle(ChatFormatting.GREEN)));
        }
        int wide = Math.max(130, out.stream().mapToInt(f::width).max().orElse(0)); // the advice is no wider than the reckoning
        if (Config.TOOL_SPEED.get()) out.add(GROUND.size() + 1, Component.translatable("runo.screen.pace.tip").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        return out.stream().flatMap(x -> f.split(x, wide).stream()).toList();
    }

    private static Component line(Component what, double pace, @Nullable Component more) {
        var c = what.copy().withStyle(ChatFormatting.GRAY);
        if (pace >= 0) c.append("  ").append(Component.literal(Hud.number(Math.round(pace)) + "/s").withStyle(ChatFormatting.WHITE));
        return more == null ? c : c.append("  ").append(more);
    }

    /** What a free place takes: a tool or some hourglasses, that come and go in it like a thought. {@code paper} is the colour of the place. */
    static void ghost(GuiGraphics g, int x, int y, int place, int paper) {
        double t = Light.time() / EACH + FITS.size() - place * 0.16;
        float k = Mth.sin((float) (t - Math.floor(t)) * Mth.PI);
        if (k < 0.04f) return;
        g.renderFakeItem(FITS.get((int) t % FITS.size()), x, y);
        g.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, (int) (255 * (1 - 0.42f * k)) << 24 | paper & 0xFFFFFF);
    }

    /** What it says of itself, in a book or in a stone. */
    static Component free(String where) {
        return Component.translatable("runo.screen." + where, Rack.GLASSES, Config.GLASS_HASTE.get());
    }
}
