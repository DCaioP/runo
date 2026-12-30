package runo.core;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.registry.ModRegistry;

import java.util.List;
import java.util.function.IntFunction;

/** The places of a book, or of a monolith, for what does the work: a tool in each, which does the breaking, or some hourglasses, which hurry it. In a book, a gift as well. */
public final class Rack {
    public static final int SLOTS = 5;
    /** The most hourglasses in one place. */
    public static final int GLASSES = 5;
    /** What {@link #best} answers when bare hands will do, and when nothing here can take the block. */
    public static final int HAND = -1, NOTHING = -2;
    /** Not one of the places, but whatever is best in them: what somebody can choose to break with, beside each tool. */
    public static final int ANY = SLOTS;
    /** How fast an iron tool is at its own work: the measure of all the others. */
    private static final float IRON = 6;
    private static final double SLOWEST = 0.6, FASTEST = 3;
    private final IntFunction<ItemStack> tools;
    /** Slot the owner insists on, or -1 to let the book choose. */
    private final int locked;

    public Rack(IItemHandler tools, int locked) {
        this(tools::getStackInSlot, locked);
    }

    public Rack(List<ItemStack> tools, int locked) {
        this(tools::get, locked);
    }

    private Rack(IntFunction<ItemStack> tools, int locked) {
        this.tools = tools;
        this.locked = locked >= 0 && isTool(tools.apply(locked)) ? locked : -1; // a lock on an empty place waits for a tool to come back
    }

    public static boolean isTool(ItemStack s) {
        return !s.isEmpty() && s.getMaxStackSize() == 1 && !isGift(s) && (s.getItem() instanceof net.minecraft.world.item.DiggerItem || s.isDamageableItem()
                || s.getItem() instanceof PickaxeItem || s.canPerformAction(net.minecraftforge.common.ToolActions.PICKAXE_DIG)
                || s.canPerformAction(net.minecraftforge.common.ToolActions.SHOVEL_DIG) || s.canPerformAction(net.minecraftforge.common.ToolActions.AXE_DIG));
    }

    public static boolean isGift(ItemStack s) {
        return s.getItem() instanceof Gift;
    }

    public static boolean isGlass(ItemStack s) {
        return s.is(ModRegistry.HOURGLASS.get());
    }

    /** Whether it may be in one of the places of a book. */
    public static boolean takes(ItemStack s) {
        return isGlass(s) || isTool(s) || isGift(s);
    }

    /** One use away from breaking counts as worn out: the book never destroys a tool. A blade pays two for each block. */
    public static boolean isWorn(ItemStack s) {
        int use = s.getItem() instanceof net.minecraft.world.item.SwordItem || s.getItem() instanceof net.minecraft.world.item.TridentItem ? 2 : 1;
        return s.isDamageableItem() && s.getDamageValue() >= s.getMaxDamage() - use;
    }

    /** How many hourglasses count, in all of the places. */
    public int glasses() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) if (isGlass(tools.apply(i))) n += Math.min(GLASSES, tools.apply(i).getCount());
        return n;
    }

    public boolean hasTools() {
        for (int i = 0; i < SLOTS; i++) if (isTool(tools.apply(i))) return true;
        return false;
    }

    // ---- to break by hand with one of them, chosen by its place or as ANY

    public boolean wields(int chosen) {
        return chosen == ANY ? hasTools() : chosen >= 0 && chosen < SLOTS && isTool(tools.apply(chosen));
    }

    /** The place of the tool that takes that block, or {@link #HAND} when none of them does it better than what is in the hand. */
    public int wielded(int chosen, BlockState state) {
        return chosen == ANY ? Math.max(HAND, best(state)) : wields(chosen) ? chosen : HAND;
    }

    /** The place of the tool that would take that block and must not, for it would be its last, or {@link #HAND}. */
    public int spent(int chosen, BlockState state) {
        if (chosen != ANY) return wields(chosen) && isWorn(tools.apply(chosen)) ? chosen : HAND;
        if (best(state) == NOTHING) for (int i = 0; i < SLOTS; i++) if (isTool(tools.apply(i)) && isWorn(tools.apply(i)) && tools.apply(i).isCorrectToolForDrops(state)) return i;
        return HAND;
    }

    /** Best tool for a block; EMPTY when bare hands will do; null when nothing here can take it. */
    @Nullable
    public ItemStack pick(BlockState state) {
        int i = best(state);
        return i == NOTHING ? null : i == HAND ? ItemStack.EMPTY : tools.apply(i);
    }

    /**
     * Where the best tool for a block is, or {@link #HAND}, or {@link #NOTHING}. The fastest one, with its Efficiency; but between two that are the same without it,
     * the one that comes first keeps its blocks when it has a Fortune or a Silk Touch that the other has not.
     */
    public int best(BlockState state) {
        boolean asks = state.requiresCorrectToolForDrops();
        int best = asks ? NOTHING : HAND, plain = best;
        float speed = 1, bare = 1;
        for (int i = 0; i < SLOTS; i++) {
            if (locked >= 0 && i != locked) continue;
            var s = tools.apply(i);
            if (!isTool(s) || isWorn(s) || asks && !s.isCorrectToolForDrops(state)) continue;
            float raw = s.getDestroySpeed(state), v = speed(s, raw);
            if (best == NOTHING || v > speed) {
                best = i;
                speed = v;
            }
            if (plain == NOTHING || raw > bare) {
                plain = i;
                bare = raw;
            }
        }
        return plain != best && plain >= 0 && best >= 0 && (gives(plain, best, Enchantments.BLOCK_FORTUNE) || gives(plain, best, Enchantments.SILK_TOUCH)) ? plain : best;
    }

    private boolean gives(int one, int other, Enchantment what) {
        return tools.apply(one).getEnchantmentLevel(what) > tools.apply(other).getEnchantmentLevel(what);
    }

    /** As the game reckons it for a hand: Efficiency only helps a tool that is made for the block. */
    private static float speed(ItemStack s, float raw) {
        int e = raw > 1 ? s.getEnchantmentLevel(Enchantments.BLOCK_EFFICIENCY) : 0;
        return e > 0 ? raw + e * e + 1 : raw;
    }

    /**
     * How many times as fast as with iron that tool cuts that block; EMPTY for bare hands. The root, so that better tools always pay, and none of them makes the others useless.
     */
    public static double bite(ItemStack tool, BlockState state) {
        return Config.TOOL_SPEED.get() ? Mth.clamp(Math.sqrt(speed(tool, tool.isEmpty() ? 1 : tool.getDestroySpeed(state)) / IRON), SLOWEST, FASTEST) : 1;
    }

    /** Hourglasses that had a place of their own go to the first ones that are free. */
    public static void settle(net.minecraftforge.items.IItemHandlerModifiable to, ItemStack glasses) {
        for (int i = 0; i < SLOTS && !glasses.isEmpty(); i++) if (to.getStackInSlot(i).isEmpty()) to.setStackInSlot(i, glasses.split(GLASSES));
    }

    /** The places as they are kept: a tool or some hourglasses in each. */
    public static class Places extends net.minecraftforge.items.ItemStackHandler {
        public Places(int size) {
            super(size);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack s) {
            return isGlass(s) || isTool(s);
        }

        /** Without telling anybody: for what is only gone for a moment. */
        public void swap(int slot, ItemStack s) {
            stacks.set(slot, s);
        }

        @Override
        public int getSlotLimit(int slot) {
            return GLASSES;
        }

        /** Only hourglasses go together. */
        @Override
        protected int getStackLimit(int slot, @NotNull ItemStack s) {
            return isGlass(s) ? super.getStackLimit(slot, s) : 1;
        }
    }
}
