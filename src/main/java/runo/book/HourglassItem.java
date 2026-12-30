package runo.book;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.core.Rack;

import java.util.List;

/** Hurries what is placed, painted and moved by the book or the monolith it is put in. What is broken goes by the tools. */
public final class HourglassItem extends Item {
    public HourglassItem(Properties p) {
        super(p);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack s, @Nullable Level level, @NotNull List<Component> tip, @NotNull TooltipFlag flag) {
        tip.add(Component.translatable("runo.tip.hourglass", Config.SERVER_SPEC.isLoaded() ? Config.GLASS_HASTE.get() : Config.GLASS_HASTE.getDefault()).withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("runo.tip.hourglass.not").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("runo.tip.hourglass.most", Rack.GLASSES).withStyle(ChatFormatting.GRAY));
    }
}
