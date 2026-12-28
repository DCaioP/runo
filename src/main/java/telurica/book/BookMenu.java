package telurica.book;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;
import telurica.core.Rack;
import telurica.registry.ModRegistry;

/** Pages and tools go in and out of the grimoire here. Slots off the current leaf are hidden by the screen. */
public final class BookMenu extends AbstractContainerMenu {
    /** Where the open book sits on the screen, and the inventory under it. */
    public static final int WIDTH = 288, HEIGHT = 238, INV_X = 64, INV_Y = 155;
    public static final int OWN = BookData.PAGES + Rack.SLOTS;
    @Nullable private final BookData data;
    /** Client side: whether the leaf with the slots is the one showing. */
    public boolean slotsShown = true;

    private final class LeafSlot extends SlotItemHandler {
        LeafSlot(IItemHandler h, int i, int x, int y) {
            super(h, i, x, y);
        }

        @Override
        public boolean isActive() {
            return slotsShown;
        }
    }

    private final class BagSlot extends Slot {
        BagSlot(Inventory inv, int i, int x, int y) {
            super(inv, i, x, y);
        }

        @Override
        public boolean isActive() {
            return slotsShown;
        }
    }

    public BookMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, null, new BookData(new java.util.UUID(0, 0), () -> {}));
    }

    public BookMenu(int id, Inventory inv, BookData d) {
        this(id, inv, d, d);
    }

    private BookMenu(int id, Inventory inv, @Nullable BookData real, BookData d) {
        super(ModRegistry.BOOK_MENU.get(), id);
        data = real;
        IItemHandler pages = d.pages, tools = d.tools;
        for (int i = 0; i < BookData.BAR; i++) addSlot(new LeafSlot(pages, i, 29 + i % 3 * 36, 28 + i / 3 * 36));
        for (int i = BookData.BAR; i < BookData.PAGES; i++) addSlot(new LeafSlot(pages, i, 157 + (i - BookData.BAR) * 23, 28));
        for (int i = 0; i < Rack.SLOTS; i++) addSlot(new LeafSlot(tools, i, 166 + i * 36, 74));
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++) addSlot(new BagSlot(inv, 9 + y * 9 + x, INV_X + x * 18, INV_Y + y * 18));
        for (int x = 0; x < 9; x++) addSlot(new BagSlot(inv, x, INV_X + x * 18, INV_Y + 58));
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var s = slot.getItem();
        var was = s.copy();
        if (index < OWN) {
            if (!moveItemStackTo(s, OWN, slots.size(), true)) return ItemStack.EMPTY;
        } else if (Page.of(s) == Page.LINK ? !moveItemStackTo(s, BookData.BAR, BookData.PAGES, false) && !moveItemStackTo(s, 0, BookData.BAR, false)
                : !moveItemStackTo(s, 0, OWN, false)) return ItemStack.EMPTY;
        if (s.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return was;
    }

    @Override
    public boolean stillValid(Player p) {
        return data == null || p instanceof ServerPlayer s && !Grimoire.find(s).isEmpty();
    }
}
