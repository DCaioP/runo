package runo.block;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.book.Works;
import runo.registry.ModRegistry;

public final class MonolithMenu extends AbstractContainerMenu {
    @Nullable private final MonolithBlockEntity monolith;
    private final Player viewer;
    private int since;
    private boolean told;
    /** Energy in thousands, capacity in thousands, progress in thousandths or -1, status, side of the largest draft, what it is tied to, drafts waiting, how far a draft may be, and blocks a second. */
    public final ContainerData data;

    public MonolithMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, new ItemStackHandler(MonolithBlockEntity.SLOTS) {
            @Override
            public int getSlotLimit(int slot) {
                return MonolithBlockEntity.limit(slot);
            }
        }, null, new SimpleContainerData(9));
        buf.readBlockPos();
    }

    public MonolithMenu(int id, Inventory inv, MonolithBlockEntity m) {
        this(id, inv, m.items, m, new ContainerData() {
            private int supply, askedAt = -1;

            @Override
            public int get(int i) {
                return switch (i) {
                    case 0 -> m.energy() / 1000;
                    case 1 -> Config.MONOLITH_CAPACITY.get() / 1000;
                    case 2 -> m.working ? (int) (m.progress * 1000) : -1;
                    case 3 -> m.status;
                    case 4 -> m.side();
                    case 5 -> supply();
                    case 6 -> m.waiting();
                    case 7 -> m.range();
                    default -> (int) m.speed();
                };
            }

            /** Asked for at every tick, and it does not change that often. */
            private int supply() {
                if (askedAt < 0 || inv.player.tickCount - askedAt >= 10) {
                    supply = inv.player instanceof ServerPlayer p ? m.supply(p) : 0;
                    askedAt = inv.player.tickCount;
                }
                return supply;
            }

            @Override
            public void set(int i, int v) {}

            @Override
            public int getCount() {
                return 9;
            }
        });
    }

    private MonolithMenu(int id, Inventory inv, IItemHandler items, @Nullable MonolithBlockEntity m, ContainerData data) {
        super(ModRegistry.MONOLITH_MENU.get(), id);
        monolith = m;
        viewer = inv.player;
        this.data = data;
        for (int i = 0; i < 3; i++) addSlot(new SlotItemHandler(items, i, 12 + i * 20, 36));
        addSlot(new SlotItemHandler(items, MonolithBlockEntity.HEART, 118, 36));
        addSlot(new SlotItemHandler(items, MonolithBlockEntity.GLASS, 146, 36));
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++) addSlot(new Slot(inv, 9 + y * 9 + x, 8 + x * 18, 104 + y * 18));
        for (int x = 0; x < 9; x++) addSlot(new Slot(inv, x, 8 + x * 18, 162));
        addDataSlots(data);
    }

    /** What it has to do, twice a second. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (monolith == null || !(viewer instanceof ServerPlayer p) || since++ % 10 != 0) return;
        var tasks = runo.book.Grimoire.stone(p, monolith);
        if (told || !tasks.isEmpty()) runo.net.Net.to(p, new runo.net.ToClient.Stone(tasks));
        told = !tasks.isEmpty();
    }

    /** Stops the work with that number, counted from the one that is going on, and gives the rest of the draft back. */
    @Override
    public boolean clickMenuButton(Player p, int button) {
        if (monolith == null || !(monolith.getLevel() instanceof ServerLevel level)) return false;
        var works = Works.of(level.getServer());
        var all = works.atStone(level, monolith.getBlockPos());
        var job = button < 0 || button >= all.size() ? null : all.get(button);
        since = 0;
        if (job == null || !job.owner.equals(p.getUUID()) && !p.hasPermissions(2)) return false;
        works.stop(level.getServer(), job, true);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var s = slot.getItem();
        var was = s.copy();
        int own = MonolithBlockEntity.SLOTS;
        if (index < own ? !moveItemStackTo(s, own, slots.size(), true) : !moveItemStackTo(s, 0, own, false)) return ItemStack.EMPTY;
        if (s.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return was;
    }

    @Override
    public boolean stillValid(Player p) {
        return monolith == null || !monolith.isRemoved() && p.distanceToSqr(monolith.getBlockPos().getCenter()) < 100;
    }
}
