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
import runo.Config;
import runo.core.Rack;

import java.util.ArrayList;
import java.util.List;

/** How fast a work goes, and why: the number over the places of a book or of a stone, the reckoning behind it, and what a free place is for. */
final class Pace {
    /** What there is to be cut, and a block that stands for it: one for each kind of tool. */
    private record Ground(String name, BlockState block) {}

    private static final List<Ground> GROUND = List.of(new Ground("stone", Blocks.STONE.defaultBlockState()), new Ground("earth", Blocks.DIRT.defaultBlockState()), new Ground("wood", Blocks.OAK_LOG.defaultBlockState()));
    /** What shows in a free place, one after the other: it may be any of them. */
    private static final List<ItemStack> FITS = List.of(new ItemStack(Items.IRON_PICKAXE), Floating.GLASS, new ItemStack(Items.IRON_SHOVEL), Floating.GLASS, new ItemStack(Items.IRON_AXE), Floating.GLASS);
    private static final double RUN = 0.7, EACH = 2.4;

    /** Where the number runs from, and to, and since when. */
    private double from = -1, to = -1, since = -10;

    /** The number, running to where it should be, with its end at {@code right}. Gives how wide it is. */
    int draw(GuiGraphics g, Font f, int right, int y, double pace, String unit, int calm, int lit) {
        double t = Light.time();
        if (to < 0) from = to = pace; // the screen has just opened
        else if (pace != to) {
            from = now(t);
            to = pace;
            since = t;
        }
        var text = unit.replace("%s", Hud.number(Math.round(now(t))));
        float fresh = (float) Mth.clamp(1 - (t - since) / (RUN * 2), 0, 1);
        int w = f.width(text), rgb = Light.mix(calm & 0xFFFFFF, lit & 0xFFFFFF, fresh);
        g.drawString(f, text, right - w, y, 0xFF000000 | rgb, false);
        return w;
    }

    private double now(double t) {
        double k = Mth.clamp((t - since) / RUN, 0, 1);
        return Mth.lerp(1 - (1 - k) * (1 - k) * (1 - k), from, to);
    }

    /** The reckoning, in lines: what it begins with, what the hourglasses add, and how fast each kind of ground is cut with the tools there are. */
    static List<FormattedCharSequence> why(Font f, Component whose, int base, Rack places, Rack tools) {
        int glasses = places.glasses();
        double pace = Config.speed(base, glasses);
        var out = new ArrayList<FormattedText>();
        out.add(Component.translatable("runo.screen.speed", Hud.number(Math.round(pace))).withStyle(ChatFormatting.GOLD));
        out.add(line(whose, base, null));
        if (glasses > 0) out.add(line(Component.literal(glasses + " × ").append(Floating.GLASS.getHoverName().copy().withStyle(ChatFormatting.GRAY)), -1, glasses * Config.GLASS_SPEED.get()));
        out.add(Component.translatable("runo.screen.pace.cut").withStyle(ChatFormatting.GOLD));
        for (var x : GROUND) {
            var tool = tools.pick(x.block);
            double k = tool == null ? 0 : Rack.bite(tool, x.block);
            var name = Component.translatable("runo.screen.pace." + x.name);
            out.add(tool == null ? name.withStyle(ChatFormatting.GRAY).append(Component.literal("  ")).append(Component.translatable("runo.screen.pace.none").withStyle(ChatFormatting.RED)) : line(name, Math.round(pace * k), (int) Math.round(k * 100) - 100));
        }
        if (Config.TOOL_SPEED.get()) out.add(Component.translatable("runo.screen.pace.tip").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        int wide = Math.max(130, out.subList(0, out.size() - 1).stream().mapToInt(f::width).max().orElse(0)); // the advice is no wider than the reckoning
        return out.stream().flatMap(x -> f.split(x, wide).stream()).toList();
    }

    private static Component line(Component what, long pace, @org.jetbrains.annotations.Nullable Integer percent) {
        var c = what.copy().withStyle(ChatFormatting.GRAY);
        if (pace >= 0) c.append(Component.literal("  " + Hud.number(pace) + "/s").withStyle(ChatFormatting.WHITE));
        if (percent != null && percent != 0) c.append(Component.literal("  " + (percent > 0 ? "+" : "−") + Math.abs(percent) + "%").withStyle(percent > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
        return c;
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
        return Component.translatable("runo.screen." + where, Rack.GLASSES, Config.GLASS_SPEED.get());
    }
}
