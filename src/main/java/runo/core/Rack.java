package runo.core;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/** The three tools that really do the breaking. */
public final class Rack {
    public static final int SLOTS = 3;
    /** The most hourglasses that count, in a book or in a monolith. */
    public static final int GLASSES = 4;
    private final IItemHandler tools;
    /** Slot the owner insists on, or -1 to let the book choose. */
    private final int locked;

    public Rack(IItemHandler tools, int locked) {
        this.tools = tools;
        this.locked = locked >= 0 && isGift(tools.getStackInSlot(locked)) ? -1 : locked; // a power breaks nothing
    }

    public static boolean isTool(ItemStack s) {
        return !s.isEmpty() && s.getMaxStackSize() == 1 && (s.getItem() instanceof net.minecraft.world.item.DiggerItem || s.isDamageableItem()
                || s.getItem() instanceof PickaxeItem || s.canPerformAction(net.minecraftforge.common.ToolActions.PICKAXE_DIG)
                || s.canPerformAction(net.minecraftforge.common.ToolActions.SHOVEL_DIG) || s.canPerformAction(net.minecraftforge.common.ToolActions.AXE_DIG));
    }

    public static boolean isGift(ItemStack s) {
        return s.getItem() instanceof Gift;
    }

    /** One use away from breaking counts as worn out: the book never destroys a tool. */
    public static boolean isWorn(ItemStack s) {
        return s.isDamageableItem() && s.getDamageValue() >= s.getMaxDamage() - 1;
    }

    /** Best tool for a block; EMPTY when bare hands will do; null when nothing here can take it. */
    @Nullable
    public ItemStack pick(BlockState state) {
        ItemStack best = ItemStack.EMPTY;
        float speed = 1;
        boolean right = !state.requiresCorrectToolForDrops();
        for (int i = 0; i < tools.getSlots(); i++) {
            if (locked >= 0 && i != locked) continue;
            var s = tools.getStackInSlot(i);
            if (s.isEmpty() || isGift(s) || isWorn(s)) continue;
            boolean fits = s.isCorrectToolForDrops(state);
            if (!right && !fits) continue;
            float v = s.getDestroySpeed(state);
            if (!right || v > speed) {
                best = s;
                speed = v;
                right = true;
            }
        }
        return right ? best : null;
    }
}
