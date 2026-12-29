package runo.core;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import java.util.List;
import java.util.function.ObjLongConsumer;

/** Somewhere blocks come from and go to. Only plain items count: a named or enchanted stack is left alone. */
public interface Stock {
    long count(Item item);

    /** Takes up to {@code n}; returns how many were really taken. */
    int take(Item item, int n);

    /** Stores the stack; returns how many did not fit. */
    int give(ItemStack stack, boolean simulate);

    /** Tells every plain item there is and how many of it; one may be told more than once. */
    void tell(ObjLongConsumer<Item> to);

    static boolean plain(ItemStack s, Item item) {
        return s.is(item) && !s.hasTag();
    }

    record OfPlayer(Player player) implements Stock {
        @Override
        public long count(Item item) {
            long n = 0;
            for (var s : player.getInventory().items) if (plain(s, item)) n += s.getCount();
            return n;
        }

        @Override
        public void tell(ObjLongConsumer<Item> to) {
            for (var s : player.getInventory().items) if (!s.isEmpty() && !s.hasTag()) to.accept(s.getItem(), s.getCount());
        }

        @Override
        public int take(Item item, int n) {
            int left = n;
            var items = player.getInventory().items;
            for (int i = items.size() - 1; i >= 0 && left > 0; i--) {
                var s = items.get(i);
                if (!plain(s, item)) continue;
                int k = Math.min(left, s.getCount());
                s.shrink(k);
                left -= k;
            }
            return n - left;
        }

        @Override
        public int give(ItemStack stack, boolean simulate) {
            Inventory inv = player.getInventory();
            if (simulate) {
                int left = stack.getCount();
                for (var s : inv.items) {
                    if (s.isEmpty()) left -= stack.getMaxStackSize();
                    else if (ItemStack.isSameItemSameTags(s, stack)) left -= s.getMaxStackSize() - s.getCount();
                    if (left <= 0) return 0;
                }
                return left;
            }
            var copy = stack.copy();
            // Not Inventory.add: in creative it swallows what does not fit.
            for (int pass = 0; pass < 2 && !copy.isEmpty(); pass++)
                for (int i = 0; i < inv.items.size() && !copy.isEmpty(); i++) {
                    var s = inv.items.get(i);
                    if (pass == 0 && !s.isEmpty() && ItemStack.isSameItemSameTags(s, copy)) {
                        int k = Math.min(copy.getCount(), s.getMaxStackSize() - s.getCount());
                        s.grow(k);
                        copy.shrink(k);
                    } else if (pass == 1 && s.isEmpty()) inv.items.set(i, copy.split(copy.getMaxStackSize()));
                }
            return copy.getCount();
        }
    }

    record OfHandler(IItemHandler handler) implements Stock {
        @Override
        public long count(Item item) {
            long n = 0;
            for (int i = 0; i < handler.getSlots(); i++) {
                var s = handler.getStackInSlot(i);
                if (plain(s, item)) n += s.getCount();
            }
            return n;
        }

        @Override
        public void tell(ObjLongConsumer<Item> to) {
            for (int i = 0; i < handler.getSlots(); i++) {
                var s = handler.getStackInSlot(i);
                if (!s.isEmpty() && !s.hasTag()) to.accept(s.getItem(), s.getCount());
            }
        }

        @Override
        public int take(Item item, int n) {
            int left = n;
            for (int i = 0; i < handler.getSlots() && left > 0; i++)
                while (left > 0 && plain(handler.getStackInSlot(i), item)) {
                    int got = handler.extractItem(i, left, false).getCount();
                    if (got == 0) break;
                    left -= got;
                }
            return n - left;
        }

        @Override
        public int give(ItemStack stack, boolean simulate) {
            var rest = stack.copy();
            for (int i = 0; i < handler.getSlots() && !rest.isEmpty(); i++) rest = handler.insertItem(i, rest, simulate);
            return rest.getCount();
        }
    }

    /** Several places as one; asked in order when taking and in the reverse order when giving. */
    record Of(List<Stock> parts) implements Stock {
        @Override
        public long count(Item item) {
            long n = 0;
            for (var p : parts) n += p.count(item);
            return n;
        }

        @Override
        public void tell(ObjLongConsumer<Item> to) {
            for (var p : parts) p.tell(to);
        }

        @Override
        public int take(Item item, int n) {
            int left = n;
            for (var p : parts) if (left > 0) left -= p.take(item, left);
            return n - left;
        }

        @Override
        public int give(ItemStack stack, boolean simulate) {
            var rest = stack.copy();
            for (int i = parts.size() - 1; i >= 0 && !rest.isEmpty(); i--) rest.setCount(parts.get(i).give(rest, simulate));
            return rest.getCount();
        }
    }
}
