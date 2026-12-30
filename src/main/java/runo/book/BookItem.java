package runo.book;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import runo.Config;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The grimoire in the hand. It only carries its energy and whose it is: what is written in it is kept by the
 * world, so calling a lost book back never copies anything.
 */
public final class BookItem extends Item {
    public static final String ENERGY = "Energy", BOOK = "Book", OWNER = "Owner";
    public final int cover;

    public BookItem(int cover, Properties p) {
        super(p);
        this.cover = cover;
    }

    public static int capacity(ItemStack s) {
        return s.getItem() instanceof BookItem b && Config.SERVER_SPEC.isLoaded() ? Config.CAPACITY[b.cover].get() : 100_000;
    }

    /** The way it is written where it is read; a server has no language of its own. */
    static String number(long n) {
        return net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient() ? runo.client.Words.number(n) : String.format("%,d", n);
    }

    public static int energy(ItemStack s) {
        return s.hasTag() ? s.getTag().getInt(ENERGY) : 0;
    }

    public static void setEnergy(ItemStack s, int e) {
        s.getOrCreateTag().putInt(ENERGY, Math.max(0, Math.min(e, capacity(s))));
    }

    @Nullable
    public static UUID bookId(ItemStack s) {
        return s.hasTag() && s.getTag().hasUUID(BOOK) ? s.getTag().getUUID(BOOK) : null;
    }

    public static void bind(ItemStack s, UUID book, Player owner) {
        CompoundTag t = s.getOrCreateTag();
        t.putUUID(BOOK, book);
        t.putString(OWNER, owner.getGameProfile().getName());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var s = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) Grimoire.openPages(p, s);
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack a, ItemStack b, boolean slotChanged) {
        return slotChanged || !a.is(b.getItem());
    }

    /** Its energy comes and goes while it is held, as when it carries somebody through the air: that is not another book, and what is being broken stays half broken. */
    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack a, ItemStack b) {
        return !a.is(b.getItem());
    }

    @Override
    public boolean isBarVisible(ItemStack s) {
        return energy(s) > 0;
    }

    @Override
    public int getBarWidth(ItemStack s) {
        return Math.round(13f * energy(s) / capacity(s));
    }

    @Override
    public int getBarColor(ItemStack s) {
        return 0xFFC94A;
    }

    @Override
    public boolean isFoil(ItemStack s) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        if (s.hasTag() && s.getTag().contains(OWNER)) tip.add(Component.translatable("runo.tip.owner", s.getTag().getString(OWNER)).withStyle(ChatFormatting.GOLD));
        else tip.add(Component.translatable("runo.tip.blank").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("runo.tip.energy", number(energy(s)), number(capacity(s))).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("runo.tip.pages", Component.keybind("key.runo.leaves").withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("runo.tip.float").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(runo.client.BookItemRenderer.EXTENSION);
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new Battery(stack);
    }

    private static final class Battery implements ICapabilityProvider, IEnergyStorage {
        private final ItemStack stack;
        private final LazyOptional<IEnergyStorage> me = LazyOptional.of(() -> this);

        Battery(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, net.minecraft.core.@Nullable Direction side) {
            return ForgeCapabilities.ENERGY.orEmpty(cap, me);
        }

        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int in = Math.max(0, Math.min(max, getMaxEnergyStored() - getEnergyStored()));
            if (!simulate && in > 0) setEnergy(stack, getEnergyStored() + in);
            return in;
        }

        @Override
        public int extractEnergy(int max, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return energy(stack);
        }

        @Override
        public int getMaxEnergyStored() {
            return capacity(stack);
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
