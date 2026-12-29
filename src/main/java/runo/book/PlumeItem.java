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
import runo.core.Gift;

import java.util.List;

/** Among the tools of the grimoire it lends flight to whoever has the book open. What it does is in {@link Wings}. */
public final class PlumeItem extends Item implements Gift {
    public PlumeItem(Properties p) {
        super(p);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack s, @Nullable Level level, @NotNull List<Component> tip, @NotNull TooltipFlag flag) {
        tip.add(Component.translatable("runo.tip.plume").withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("runo.tip.plume.where", Config.SERVER_SPEC.isLoaded() ? Config.FLIGHT.get() : Config.FLIGHT.getDefault()).withStyle(ChatFormatting.GRAY));
    }
}
