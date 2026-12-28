package telurica.book;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import telurica.Config;
import telurica.registry.ModRegistry;

import java.util.List;

/** The first fuel: used in the hand, it lights up the grimoire being carried. */
public final class ShardItem extends Item {
    public ShardItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var s = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(s, true);
        var book = Grimoire.find(p);
        if (book.isEmpty() || BookItem.energy(book) >= BookItem.capacity(book)) return InteractionResultHolder.fail(s);
        BookItem.setEnergy(book, (int) Math.min(Integer.MAX_VALUE, (long) BookItem.energy(book) + Config.SHARD_ENERGY.get()));
        if (!player.getAbilities().instabuild) s.shrink(1);
        level.playSound(null, player.blockPosition(), ModRegistry.SOUND_CHARGE.get(), SoundSource.PLAYERS, 0.8f, 0.9f + level.random.nextFloat() * 0.2f);
        p.displayClientMessage(Component.translatable("telurica.tip.energy", String.format("%,d", BookItem.energy(book)), String.format("%,d", BookItem.capacity(book))).withStyle(ChatFormatting.GOLD), true);
        return InteractionResultHolder.consume(s);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        if (Config.SERVER_SPEC.isLoaded()) tip.add(Component.translatable("telurica.tip.shard", String.format("%,d", Config.SHARD_ENERGY.get())).withStyle(ChatFormatting.GRAY));
    }
}
