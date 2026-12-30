package runo.book;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import runo.core.BlockMap;
import runo.core.Draft;
import runo.core.Job;
import runo.core.Journal;
import runo.core.Mix;
import runo.core.Mold;
import runo.core.Op;
import runo.core.Plan;
import runo.core.Rack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Everything written in one player's grimoire. */
public final class BookData {
    /** Two bars of nine: there is room for one page of each kind, and any of them can be held without opening the book. */
    public static final int BAR = 9, PAGES = 2 * BAR, DRAFTS = 2;
    /** What an access point writes on an item put in it. */
    private static final String LINKED = "runoLink";

    public final UUID owner;
    /** The one book that answers to this player. */
    @Nullable public UUID book;
    public boolean awakened;
    public int lock = -1;
    @Nullable public GlobalPos link;
    @Nullable public Plan plan;
    @Nullable public BoundingBox selection;
    @Nullable public String selectionDim;
    /** The mirror of the Plumb, and the world it stands in. */
    @Nullable public runo.core.Flip flip;
    @Nullable public String flipDim;
    public final List<BlockState> palette = new ArrayList<>();
    /** What the seed sows. */
    public final List<BlockState> plants = new ArrayList<>();
    /** How the ways of the trail are made, and which of them is in use: -1 for none, when it is made of the blocks that were picked. */
    public final List<Mold> molds = new ArrayList<>(Mold.ready());
    public int mold = -1;
    /** Which block the moss puts in the place of which. */
    public runo.core.Pairs pairs = runo.core.Pairs.NONE;
    public final Draft[] drafts = new Draft[DRAFTS];
    private final Runnable dirty;
    /** The draft as it was when the gesture that goes on began. */
    @Nullable private Before before;

    private record Before(Draft draft, int gesture, runo.core.BlockMap map) {}

    /** What a gesture started from: chipping and sowing look at that and not at what they have done since, or a hand that rests would eat a hole. */
    public runo.core.BlockMap before(Draft draft, int gesture) {
        if (gesture == 0) return draft.map;
        if (before == null || before.draft != draft || before.gesture != gesture) before = new Before(draft, gesture, draft.map.copy());
        return before.map;
    }

    public void forget() {
        before = null;
    }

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
            read(getStackInSlot(slot));
            changed();
        }
    };
    /** What does the work, what hurries it, and what gives powers: each place takes a tool, some hourglasses or a gift, and of each gift there is one. */
    public final Rack.Places tools = new Rack.Places(Rack.SLOTS) {
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack s) {
            if (!Rack.isGift(s)) return super.isItemValid(slot, s);
            for (int i = 0; i < getSlots(); i++) if (i != slot && getStackInSlot(i).is(s.getItem())) return false;
            return true;
        }

        @Override
        protected void onContentsChanged(int slot) {
            if (slot == lock && !getStackInSlot(slot).isEmpty() && !Rack.isTool(getStackInSlot(slot))) lock = -1;
            changed();
        }
    };

    /** Drafts that came back from a Monolith and found both places taken. They wait for one. */
    public final ArrayDeque<Draft> spare = new ArrayDeque<>();

    // ---- only while the game runs
    public boolean open, floating, inHand;
    /** In creative: every rune is at hand, lent, and what is really in the pages waits there untouched until survival comes back. */
    public boolean free;
    /** The page that was open when they were lent. */
    private int own;
    /** Where each of them is then, by how much it is used: the ones for the land on the first bar, and on the other those that build, measure and copy. */
    public static final List<Page> LENT = List.of(Page.PLAIN, Page.WIND, Page.SLOPE, Page.SPROUT, Page.WELL, Page.MOUNTAIN, Page.PEBBLE, Page.RAIN, Page.MOSS,
            Page.TRAIL, Page.COMPASS, Page.RIVER, Page.TIDE, Page.SEED, Page.STAKE, Page.PLATE, Page.PLUMB, Page.LINK);
    public final Wings wings = new Wings();
    public int page;
    /** The tool was put aside for what is in the hand, until a page is chosen again. */
    public boolean bare;
    /** The place of the tool that breaks blocks by hand in the place of the rune, {@link Rack#ANY}, or {@link Rack#HAND} for none; and the one that is seen in the hand. */
    public int wield = Rack.HAND, wielded = Rack.HAND;
    /** The blocks that the game may still have to break by itself, because whoever was breaking them was done before the server was. */
    final Set<BlockPos> late = new HashSet<>();
    /** How worn the tools were when it was last told. */
    public int worn;
    /** Counts changes, against what the client already knows. */
    public int stamp, sent = -1;
    /** How many times, in which tick, the others were told what the hands are doing. */
    public int told, toldAt;
    @Nullable public runo.core.Bill bill;
    @Nullable public Draft billOf;
    public int billVersion, billAt;
    public boolean billNow;
    /** What was done, and what was taken back and can still be done again. */
    public final ArrayDeque<Object> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    /** The works that are taking a finished one back, while nothing new was drawn. */
    public final java.util.Set<UUID> returning = new java.util.HashSet<>();
    /** Drawings that are what was left of a work, until they are changed by anything but the choice of another block. */
    public final java.util.Map<Draft, Halt> halts = new java.util.IdentityHashMap<>();
    /** The last one that was cancelled: whatever else is around, it is the one that is looked at, and that goes on. */
    @Nullable public Draft cancelled;
    /** Which work the list is open at, and what that one still lacks. {@link #ALL} for all of them together, null for the drawing. */
    @Nullable public UUID looking;
    public final java.util.Map<net.minecraft.world.item.Item, Long> wants = new java.util.HashMap<>();
    public static final UUID ALL = new UUID(0, 0);
    /** What was last told about the works, and of which ones it was told what they leave. */
    @Nullable public Object queue;
    public final java.util.Set<UUID> layers = new java.util.HashSet<>();
    /** What there is to build with, as the open book was told. */
    @Nullable public Object stores;

    /** A line that somebody has in their hands: it is not in its drawing until they put it back, and if they never do it goes back as it was. */
    @Nullable Held held;
    int strand;

    record Held(Draft draft, runo.core.Strand.Taken line, int gesture) {}

    /** One stroke, kept so it can be taken back. A null state means the cell was not part of the draft. {@code strands} are the lines there were before, and {@code left} what was left out. */
    public record Stroke(Draft draft, BlockMap had, long[] added, java.util.Map<Long, Draft.Move> moves, int mountain, int gesture, List<runo.core.Strand> strands, runo.core.Left left) {
        /** Puts the draft as it was before, and gives the stroke that does the opposite. */
        public Stroke swap() {
            var map = draft.map;
            var was = new BlockMap();
            var none = new it.unimi.dsi.fastutil.longs.LongArrayList();
            boolean pinned = false;
            for (long k : added) {
                pinned |= draft.isPinned(k);
                if (map.get(k) != null) was.put(k, map.get(k), map.loose.contains(k));
                map.remove(k);
            }
            for (var e : had.cells.long2ObjectEntrySet()) {
                long k = e.getLongKey();
                pinned |= draft.isPinned(k);
                if (map.get(k) == null) none.add(k);
                else was.put(k, map.get(k), map.loose.contains(k));
                map.put(k, e.getValue(), had.loose.contains(k));
            }
            // There is one move in a draft at most, and it comes and goes whole.
            java.util.Map<Long, Draft.Move> moved = pinned ? java.util.Map.copyOf(draft.moves) : java.util.Map.of();
            if (pinned) {
                draft.moves.clear();
                draft.sources.clear();
            }
            moves.forEach(draft::addMove);
            draft.mountain = Math.max(0, draft.mountain - mountain);
            draft.version++;
            var lines = draft.strands;
            var out = draft.left;
            draft.strands = strands;
            draft.left = left;
            return new Stroke(draft, was, none.toLongArray(), moved, -mountain, 0, lines, out);
        }
    }

    public record Work(Journal journal) {}

    /** A drawing that was handed over to be done. Once it is done, its place is that of the {@link Work}. */
    public record Queued(Journal journal, Draft draft) {}

    /** Other blocks in a work that is still to be done, or one of them left out of it, and how it was before. */
    public record Dressed(Journal journal, Job.Was was) {}

    /** What the runes worked with before something was picked or let go. It is only there until the next stroke: later on nobody means that any more. */
    public record Picked(List<BlockState> palette, List<BlockState> plants, runo.core.Pairs pairs) {}

    /** A work that was cancelled, and what was left of it, which is a draft again. It can go on, and is still the same work. */
    public record Halt(Job job, Draft rest) {
        /** How much of it is done, from 0 to 100. */
        public int done() {
            return Math.max(0, job.all() - rest.map.built()) * 100 / job.all();
        }
    }

    public BookData(UUID owner, Runnable dirty) {
        this.owner = owner;
        this.dirty = dirty;
    }

    public void changed() {
        stamp++;
        dirty.run();
    }

    public Picked picked() {
        return new Picked(List.copyOf(palette), List.copyOf(plants), pairs);
    }

    /** Puts what the runes work with as it was then, and gives how it was until now. */
    Picked put(Picked was) {
        var now = picked();
        palette.clear();
        palette.addAll(was.palette);
        plants.clear();
        plants.addAll(was.plants);
        pairs = was.pairs;
        return now;
    }

    public void remember(Object step, int max) {
        if (!(step instanceof Picked)) undo.removeIf(u -> u instanceof Picked);
        undo.push(step);
        while (undo.size() > max) undo.removeLast();
    }

    /** Something new was drawn or begun: from here there is no going forward any more. */
    public void fresh() {
        redo.clear();
        returning.clear();
    }

    /** What was handed over is done, or came back half done: it is remembered in the place it has among the other steps. */
    public void done(Journal journal, int max) {
        undo.removeIf(u -> u instanceof Dressed x && x.journal == journal);
        var all = new ArrayList<>(undo);
        boolean found = false;
        for (int i = 0; i < all.size(); i++) if (all.get(i) instanceof Queued q && q.journal == journal) {
            found = true;
            all.set(i, journal.isEmpty() ? null : new Work(journal));
        }
        if (!found) {
            if (!journal.isEmpty()) remember(new Work(journal), max);
            return;
        }
        undo.clear();
        for (var x : all) if (x != null) undo.addLast(x);
    }

    /** Whatever is said about a drawing is over. */
    public void drop(Draft draft) {
        halts.remove(draft);
        if (cancelled == draft) cancelled = null;
    }

    /** The drawing that is meant from there: the one that was just cancelled, or else the closest. */
    public int slotAt(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, BlockPos at, int distance) {
        if (cancelled != null && !cancelled.isEmpty() && cancelled.dim == dim && cancelled.distance(at) < distance && slotOf(cancelled) >= 0) return slotOf(cancelled);
        return slotNear(dim, at, distance);
    }

    /** What the page in use works with. */
    public List<BlockState> mix() {
        return current() == Page.SEED ? plants : palette;
    }

    /** Keeps a mold in that place, or after the last one; none takes away what is there. */
    public void keep(int at, @Nullable Mold m) {
        if (at < 0 || at > molds.size() || at == Mold.MOST || at == molds.size() && m == null) return;
        if (m == null) {
            molds.remove(at);
            if (mold == at) mold = -1;
            else if (mold > at) mold--;
        } else if (at == molds.size()) molds.add(m);
        else molds.set(at, m);
        dirty.run();
    }

    /** What is on that page: one of the lent ones is made to be seen, and is nowhere it could be taken from. */
    public ItemStack rune(int i) {
        return free ? new ItemStack(runo.registry.ModRegistry.PAGES.get(LENT.get(i)).get()) : pages.getStackInSlot(i).copy();
    }

    /** Lends the runes, or takes them back. The one that is open stays open, wherever it is from then on. */
    void lend(boolean on) {
        var at = Page.of(rune(page));
        if (on) own = page;
        free = on;
        int to = -1;
        for (int i = 0; i < PAGES && at != null; i++) if (Page.of(rune(i)) == at) to = i;
        page = to >= 0 ? to : on ? 0 : own;
        wield(Rack.HAND);
        bill = null;
        stores = null;
        billNow = true;
    }

    public boolean has(Page p) {
        if (free) return true;
        for (int i = 0; i < PAGES; i++) if (Page.of(pages.getStackInSlot(i)) == p) return true;
        return false;
    }

    @Nullable
    public Page current() {
        return bare || wield != Rack.HAND ? null : Page.of(rune(page));
    }

    /** Takes up one of the tools, or puts it down. */
    public void wield(int chosen) {
        wield = chosen;
        if (chosen >= 0 && chosen < Rack.SLOTS) wielded = chosen;
        else if (chosen == Rack.ANY && !rack().wields(wielded)) for (int i = Rack.SLOTS - 1; i >= 0; i--) if (rack().wields(i)) wielded = i;
        stamp++;
    }

    /** The place that is locked. One that was left empty keeps its lock for the tool that comes back, and until then it locks nothing. */
    public int locked() {
        return lock >= 0 && Rack.isTool(tools.getStackInSlot(lock)) ? lock : -1;
    }

    public void lock(int slot) {
        lock = slot >= 0 && slot < Rack.SLOTS && slot != lock && Rack.isTool(tools.getStackInSlot(slot)) ? slot : -1;
        bill = null;
        changed();
    }

    /** Whether that is in one of the places: a power counts as long as it is there. */
    public boolean holds(Item it) {
        for (int i = 0; i < tools.getSlots(); i++) if (tools.getStackInSlot(i).is(it)) return true;
        return false;
    }

    public Rack rack() {
        return new Rack(tools, lock);
    }

    public static void write(ItemStack s, @Nullable GlobalPos pos) {
        s.removeTagKey(LINKED);
        if (pos != null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, pos).result().ifPresent(x -> s.getOrCreateTag().put(LINKED, x));
    }

    /** Takes over what an access point wrote on the book, or on its Link. */
    public boolean read(ItemStack s) {
        if (!s.hasTag() || !s.getTag().contains(LINKED)) return false;
        link = GlobalPos.CODEC.parse(NbtOps.INSTANCE, s.getTag().get(LINKED)).result().orElse(link);
        s.removeTagKey(LINKED);
        billNow = true;
        return true;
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
        if (flip != null) {
            t.putIntArray("flip", flip.save());
            t.putString("flipDim", String.valueOf(flipDim));
        }
        var pal = new ListTag();
        palette.forEach(s -> pal.add(NbtUtils.writeBlockState(s)));
        t.put("palette", pal);
        var sown = new ListTag();
        plants.forEach(s -> sown.add(NbtUtils.writeBlockState(s)));
        t.put("plants", sown);
        if (!pairs.to().isEmpty()) t.put("pairs", pairs.save());
        var cast = new ListTag();
        molds.forEach(m -> cast.add(m.save()));
        t.put("molds", cast);
        t.putInt("mold", mold);
        for (int i = 0; i < DRAFTS; i++) if (drafts[i] != null && !drafts[i].isEmpty()) t.put("draft" + i, drafts[i].save());
        var more = new ListTag();
        spare.forEach(x -> more.add(x.save()));
        if (!more.isEmpty()) t.put("spare", more);
        return t;
    }

    public static BookData load(HolderGetter<Block> blocks, CompoundTag t, Runnable dirty) {
        var d = new BookData(t.getUUID("owner"), dirty);
        if (t.hasUUID("book")) d.book = t.getUUID("book");
        d.awakened = t.getBoolean("awakened");
        d.lock = t.getInt("lock");
        var pages = t.getCompound("pages").copy();
        pages.putInt("Size", PAGES); // a book from when there was less room keeps every page where it was
        d.pages.deserializeNBT(pages);
        var tools = t.getCompound("tools").copy();
        tools.putInt("Size", Rack.SLOTS);
        d.tools.deserializeNBT(tools);
        // The hourglasses of a book from when they had a place of their own, beside three for the tools.
        for (Tag x : t.getCompound("glass").getList("Items", Tag.TAG_COMPOUND)) Rack.settle(d.tools, ItemStack.of((CompoundTag) x));
        if (t.contains("link")) d.link = GlobalPos.CODEC.parse(NbtOps.INSTANCE, t.get("link")).result().orElse(null);
        if (t.contains("plan")) d.plan = Plan.load(blocks, t.getCompound("plan"));
        int[] s = t.getIntArray("selection");
        if (s.length == 6) {
            d.selection = new BoundingBox(s[0], s[1], s[2], s[3], s[4], s[5]);
            d.selectionDim = t.getString("selectionDim");
        }
        d.flip = runo.core.Flip.load(t.getIntArray("flip"));
        d.flipDim = t.getString("flipDim");
        for (Tag x : t.getList("palette", Tag.TAG_COMPOUND)) if (d.palette.size() < Mix.MOST) d.palette.add(NbtUtils.readBlockState(blocks, (CompoundTag) x));
        for (Tag x : t.getList("plants", Tag.TAG_COMPOUND)) if (d.plants.size() < Mix.MOST) d.plants.add(NbtUtils.readBlockState(blocks, (CompoundTag) x));
        d.pairs = runo.core.Pairs.load(blocks, t.getCompound("pairs")); // and none, in a book from before there were any
        if (t.contains("molds")) { // a book from before there were any has those that every book begins with
            d.molds.clear();
            for (Tag x : t.getList("molds", Tag.TAG_COMPOUND)) if (d.molds.size() < Mold.MOST) d.molds.add(Mold.load(blocks, (CompoundTag) x));
            d.mold = Math.min(t.getInt("mold"), d.molds.size() - 1);
        }
        for (int i = 0; i < DRAFTS; i++) if (t.contains("draft" + i)) d.drafts[i] = Draft.load(blocks, t.getCompound("draft" + i));
        for (Tag x : t.getList("spare", Tag.TAG_COMPOUND)) {
            var draft = Draft.load(blocks, (CompoundTag) x);
            if (draft != null) d.spare.add(draft);
        }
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

    /** Where a draft is; one that was emptied and lost its place gets a free one. -1 when there is none. */
    public int slotFor(Draft d) {
        int i = slotOf(d);
        for (int k = 0; k < DRAFTS && i < 0; k++) if (drafts[k] == null || drafts[k].isEmpty()) drafts[i = k] = d;
        return i;
    }

    public int slotOf(Draft d) {
        for (int i = 0; i < DRAFTS; i++) if (drafts[i] == d) return i;
        return -1;
    }
}
