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

/** Among the tools of the grimoire it lets the hand go as far as the eye. What it does is in {@link FarHand}. */
public final class SpyglassItem extends Item implements Gift {
    public SpyglassItem(Properties p) {
        super(p);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack s, @Nullable Level level, @NotNull List<Component> tip, @NotNull TooltipFlag flag) {
        boolean known = Config.SERVER_SPEC.isLoaded();
        tip.add(Component.translatable("runo.tip.spyglass", known ? Config.HAND_REACH.get() : Config.HAND_REACH.getDefault()).withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("runo.tip.spyglass.where", known ? Config.PLACE.get() : Config.PLACE.getDefault()).withStyle(ChatFormatting.GRAY));
    }
}
