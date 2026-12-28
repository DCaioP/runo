package runo.book;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import runo.core.BlockMap;
import runo.core.Draft;
import runo.core.Journal;
import runo.core.Op;
import runo.core.Plan;
import runo.core.Rack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Everything written in one player's grimoire. */
public final class BookData {
    /** The first nine pages are the bar; the rest is the margin, for pages that work without being held open. */
    public static final int BAR = 9, PAGES = 14, DRAFTS = 2;

    public final UUID owner;
    /** The one book that answers to this player. */
    @Nullable public UUID book;
    public boolean awakened;
    public int lock = -1;
    @Nullable public GlobalPos link;
    @Nullable public Plan plan;
    @Nullable public BoundingBox selection;
    @Nullable public String selectionDim;
    public final List<BlockState> palette = new ArrayList<>();
    public final Draft[] drafts = new Draft[DRAFTS];
    private final Runnable dirty;

    public final ItemStackHandler pages = new ItemStackHandler(PAGES) {
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack s) {
            var p = Page.of(s);
            if (p == null) return false;
            for (int i = 0; i < getSlots(); i++) if (i != slot && Page.of(getStackInSlot(i)) == p) return false;
            return true;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };
    public final ItemStackHandler tools = new ItemStackHandler(Rack.SLOTS) {
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack s) {
            return Rack.isTool(s);
        }

        @Override
        protected void onContentsChanged(int slot) {
            changed();
        }
    };

    // ---- only while the game runs
    public boolean open, floating, inHand;
    public int page;
    /** Counts changes, against what the client already knows. */
    public int stamp, sent = -1;
    /** How many times, in which tick, the others were told what the hands are doing. */
    public int told, toldAt;
    @Nullable public runo.core.Bill bill;
    @Nullable public Draft billOf;
    public int billVersion, billAt;
    public boolean billNow;
    public final ArrayDeque<Object> undo = new ArrayDeque<>();

    /** One stroke, kept so it can be taken back. A null state means the cell was not part of the draft. */
    public record Stroke(Draft draft, BlockMap had, long[] added, int mountain, int gesture) {}

    public record Work(Journal journal) {}

    public BookData(UUID owner, Runnable dirty) {
        this.owner = owner;
        this.dirty = dirty;
    }

    public void changed() {
        stamp++;
        dirty.run();
    }

    public void remember(Object step, int max) {
        undo.push(step);
        while (undo.size() > max) undo.removeLast();
    }

    public boolean has(Page p) {
        for (int i = 0; i < PAGES; i++) if (Page.of(pages.getStackInSlot(i)) == p) return true;
        return false;
    }

    @Nullable
    public Page current() {
        return Page.of(pages.getStackInSlot(page));
    }

    public Rack rack() {
        return new Rack(tools, lock);
    }

    public CompoundTag save() {
        var t = new CompoundTag();
        t.putUUID("owner", owner);
        if (book != null) t.putUUID("book", book);
        t.putBoolean("awakened", awakened);
        t.putInt("lock", lock);
        t.put("pages", pages.serializeNBT());
        t.put("tools", tools.serializeNBT());
        if (link != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, link).result().ifPresent(x -> t.put("link", x));
        if (plan != null) t.put("plan", plan.save());
        if (selection != null) {
            t.putIntArray("selection", new int[]{selection.minX(), selection.minY(), selection.minZ(), selection.maxX(), selection.maxY(), selection.maxZ()});
            t.putString("selectionDim", String.valueOf(selectionDim));
        }
        var pal = new ListTag();
        palette.forEach(s -> pal.add(NbtUtils.writeBlockState(s)));
        t.put("palette", pal);
        for (int i = 0; i < DRAFTS; i++) if (drafts[i] != null && !drafts[i].isEmpty()) t.put("draft" + i, drafts[i].save());
        return t;
    }

    public static BookData load(HolderGetter<Block> blocks, CompoundTag t, Runnable dirty) {
        var d = new BookData(t.getUUID("owner"), dirty);
        if (t.hasUUID("book")) d.book = t.getUUID("book");
        d.awakened = t.getBoolean("awakened");
        d.lock = t.getInt("lock");
        d.pages.deserializeNBT(t.getCompound("pages"));
        d.tools.deserializeNBT(t.getCompound("tools"));
        if (d.pages.getSlots() != PAGES) d.pages.setSize(PAGES);
        if (d.tools.getSlots() != Rack.SLOTS) d.tools.setSize(Rack.SLOTS);
        if (t.contains("link")) d.link = GlobalPos.CODEC.parse(NbtOps.INSTANCE, t.get("link")).result().orElse(null);
        if (t.contains("plan")) d.plan = Plan.load(blocks, t.getCompound("plan"));
        int[] s = t.getIntArray("selection");
        if (s.length == 6) {
            d.selection = new BoundingBox(s[0], s[1], s[2], s[3], s[4], s[5]);
            d.selectionDim = t.getString("selectionDim");
        }
        for (Tag x : t.getList("palette", Tag.TAG_COMPOUND)) if (d.palette.size() < Op.MAX_PALETTE) d.palette.add(NbtUtils.readBlockState(blocks, (CompoundTag) x));
        for (int i = 0; i < DRAFTS; i++) if (t.contains("draft" + i)) d.drafts[i] = Draft.load(blocks, t.getCompound("draft" + i));
        return d;
    }

    /** The draft a point belongs to: the closest one in reach, or a free place. Null when both are taken by other places. */
    @Nullable
    public Draft draftFor(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, BlockPos at, int distance) {
        int i = slotNear(dim, at, distance);
        if (i >= 0) return drafts[i];
        for (int k = 0; k < DRAFTS; k++) if (drafts[k] == null || drafts[k].isEmpty()) return drafts[k] = new Draft(dim);
        return null;
    }

    public int slotNear(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, BlockPos at, int distance) {
        int best = -1;
        double near = distance;
        for (int i = 0; i < DRAFTS; i++) {
            var d = drafts[i];
            if (d == null || d.isEmpty() || d.dim != dim) continue;
            double r = d.distance(at);
            if (r < near) {
                near = r;
                best = i;
            }
        }
        return best;
    }

    public int slotOf(Draft d) {
        for (int i = 0; i < DRAFTS; i++) if (drafts[i] == d) return i;
        return -1;
    }
}
